import hashlib
import io
import os
import shutil
import sqlite3
import stat
import tempfile
import threading
import time
import uuid
import zipfile
from pathlib import Path, PurePosixPath

import docker
from fastapi import FastAPI, File, Header, HTTPException, UploadFile
from fastapi.responses import FileResponse

APP_ROOT = Path(os.getenv("COMPILATUDO_DATA", "/var/lib/compilatudo"))
DB_PATH = APP_ROOT / "jobs.sqlite3"
API_KEY = os.getenv("COMPILATUDO_API_KEY", "")
BUILDER_IMAGE = os.getenv("COMPILATUDO_BUILDER_IMAGE", "compilatudo-android-builder:0.1")
WORKSPACE_VOLUME = os.getenv("COMPILATUDO_WORKSPACE_VOLUME", "compilatudo-workspaces")
MAX_UPLOAD = 100 * 1024 * 1024
MAX_EXPANDED = 300 * 1024 * 1024
MAX_ENTRIES = 10000
BUILD_TIMEOUT = 1800
MAX_PENDING_JOBS = 2

app = FastAPI(title="CompilaTudo Build API", version="0.1.0")
build_slots = threading.BoundedSemaphore(1)


def db():
    APP_ROOT.mkdir(parents=True, exist_ok=True)
    con = sqlite3.connect(DB_PATH, timeout=30)
    con.row_factory = sqlite3.Row
    con.execute("""CREATE TABLE IF NOT EXISTS jobs (
        id TEXT PRIMARY KEY, status TEXT NOT NULL, created REAL NOT NULL,
        finished REAL, message TEXT, artifact TEXT, sha256 TEXT
    )""")
    con.commit()
    return con


def authenticate(value: str | None):
    if not API_KEY:
        raise HTTPException(503, "Serviço sem chave de API configurada.")
    if value != f"Bearer {API_KEY}":
        raise HTTPException(401, "Autenticação inválida.")


def safe_extract(data: bytes, destination: Path):
    total = 0
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        infos = archive.infolist()
        if not infos or len(infos) > MAX_ENTRIES:
            raise ValueError("Quantidade de itens inválida ou acima do limite.")
        for info in infos:
            name = info.filename.replace("\\", "/")
            path = PurePosixPath(name)
            mode = info.external_attr >> 16
            kind = stat.S_IFMT(mode)
            if path.is_absolute() or any(part in ("", ".", "..") for part in path.parts):
                raise ValueError("O ZIP contém caminho inseguro.")
            if kind not in (0, stat.S_IFREG, stat.S_IFDIR):
                raise ValueError("O ZIP contém um tipo especial de arquivo não permitido.")
            if total + info.file_size > MAX_EXPANDED:
                raise ValueError("O projeto excede 300 MB descompactados.")
            target = destination.joinpath(*path.parts)
            target.parent.mkdir(parents=True, exist_ok=True)
            if info.is_dir():
                target.mkdir(parents=True, exist_ok=True)
                continue
            with archive.open(info) as source, target.open("wb") as output:
                while True:
                    chunk = source.read(1024 * 1024)
                    if not chunk:
                        break
                    total += len(chunk)
                    if total > MAX_EXPANDED:
                        raise ValueError("O projeto excede 300 MB descompactados.")
                    output.write(chunk)
    return total


def worker(job_id: str, project: Path):
    con = db()
    container = None
    acquired = False
    try:
        build_slots.acquire()
        acquired = True
        con.execute("UPDATE jobs SET status='building', message=? WHERE id=?", ("Build Android iniciado.", job_id))
        con.commit()
        wrappers = [p for p in project.rglob("gradlew") if p.is_file() and ".gradle" not in p.parts and "build" not in p.parts]
        if not wrappers:
            raise RuntimeError("Gradle Wrapper não encontrado. Esta versão exige um projeto Android Gradle com gradlew.")
        if len(wrappers) > 1:
            raise RuntimeError("Mais de um Gradle Wrapper foi encontrado. Envie somente um projeto por ZIP.")
        build_root = wrappers[0].parent
        wrapper_properties = build_root / "gradle" / "wrapper" / "gradle-wrapper.properties"
        if not wrapper_properties.is_file():
            raise RuntimeError("gradle-wrapper.properties não encontrado.")
        properties = wrapper_properties.read_text(encoding="utf-8", errors="replace")
        distribution = next((line.split("=", 1)[1].strip().replace("\\:", ":")
                             for line in properties.splitlines()
                             if line.strip().startswith("distributionUrl=")), "")
        if not distribution.startswith("https://"):
            raise RuntimeError("O Gradle Wrapper precisa usar uma distribuição HTTPS.")
        for item in [project, *project.rglob("*")]:
            try:
                item.chmod(0o777 if item.is_dir() else 0o666)
            except OSError:
                pass
        client = docker.from_env()
        container = client.containers.run(
            BUILDER_IMAGE,
            command=["bash", "-lc", "yes | sdkmanager --licenses >/dev/null 2>&1 || true; bash ./gradlew --no-daemon --stacktrace clean assembleDebug"],
            working_dir=f"/workspace/{job_id}/project" + ("/" + build_root.relative_to(project).as_posix() if build_root != project else ""),
            volumes={WORKSPACE_VOLUME: {"bind": "/workspace", "mode": "rw"}},
            detach=True,
            user="1000:1000",
            network_mode="bridge",
            mem_limit="4g",
            nano_cpus=2_000_000_000,
            pids_limit=512,
            cap_drop=["ALL"],
            security_opt=["no-new-privileges:true"],
            read_only=True,
            tmpfs={"/tmp": "rw,nosuid,nodev,size=1g", "/home/gradle": "rw,nosuid,nodev,size=1g"},
            labels={"app": "compilatudo", "job": job_id},
        )
        try:
            result = container.wait(timeout=BUILD_TIMEOUT)
        except Exception:
            container.kill()
            raise RuntimeError("Tempo máximo de compilação excedido (30 minutos).")
        logs = container.logs(stdout=True, stderr=True).decode("utf-8", errors="replace")[-12000:]
        if result.get("StatusCode") != 0:
            raise RuntimeError("Falha na compilação. Últimas mensagens: " + logs[-5000:])
        candidates = list(project.glob("**/build/outputs/apk/debug/*.apk"))
        if not candidates:
            raise RuntimeError("Build terminou, mas nenhum APK debug foi encontrado.")
        artifact = max(candidates, key=lambda p: p.stat().st_mtime)
        if artifact.stat().st_size < 1024:
            raise RuntimeError("O APK gerado é pequeno demais para ser considerado válido.")
        with zipfile.ZipFile(artifact) as apk:
            if "AndroidManifest.xml" not in apk.namelist() or apk.testzip() is not None:
                raise RuntimeError("O APK gerado não passou na validação estrutural.")
        destination = APP_ROOT / "artifacts" / f"{job_id}.apk"
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(artifact, destination)
        digest = hashlib.sha256(destination.read_bytes()).hexdigest()
        con.execute("UPDATE jobs SET status='succeeded', finished=?, message=?, artifact=?, sha256=? WHERE id=?",
                    (time.time(), "APK debug gerado. " + logs[-2500:], str(destination), digest, job_id))
        con.commit()
    except Exception as exc:
        con.execute("UPDATE jobs SET status='failed', finished=?, message=? WHERE id=?",
                    (time.time(), str(exc)[:12000], job_id))
        con.commit()
    finally:
        if container is not None:
            try:
                container.remove(force=True)
            except Exception:
                pass
        shutil.rmtree(project.parent, ignore_errors=True)
        if acquired:
            build_slots.release()
        con.close()


@app.on_event("startup")
def recover_interrupted_jobs():
    con = db()
    con.execute(
        "UPDATE jobs SET status='failed', finished=?, message=? WHERE status IN ('queued','building')",
        (time.time(), "Serviço reiniciado durante o build; envie o projeto novamente.")
    )
    con.commit()
    con.close()
    try:
        client = docker.from_env()
        for orphan in client.containers.list(all=True, filters={"label": "app=compilatudo"}):
            try:
                orphan.remove(force=True)
            except Exception:
                pass
    except Exception:
        pass


@app.get("/health")
def health():
    return {"service": "CompilaTudo Build API", "status": "ok", "engine": "Android Gradle debug MVP"}


@app.post("/v1/builds", status_code=202)
async def create_build(file: UploadFile = File(...), authorization: str | None = Header(default=None)):
    authenticate(authorization)
    if not file.filename or not file.filename.lower().endswith(".zip"):
        raise HTTPException(400, "Envie um arquivo .zip.")
    data = await file.read(MAX_UPLOAD + 1)
    if len(data) > MAX_UPLOAD:
        raise HTTPException(413, "Arquivo acima do limite de 100 MB.")
    job_id = uuid.uuid4().hex
    parent = APP_ROOT / "workspaces" / job_id
    project = parent / "project"
    project.mkdir(parents=True, exist_ok=False)
    try:
        safe_extract(data, project)
    except (ValueError, zipfile.BadZipFile, OSError, RuntimeError) as exc:
        shutil.rmtree(parent, ignore_errors=True)
        raise HTTPException(400, f"ZIP inválido: {exc}")
    con = db()
    con.execute("BEGIN IMMEDIATE")
    active = con.execute("SELECT COUNT(*) FROM jobs WHERE status IN ('queued','building')").fetchone()[0]
    if active >= MAX_PENDING_JOBS:
        con.rollback()
        con.close()
        shutil.rmtree(parent, ignore_errors=True)
        raise HTTPException(429, "Fila temporariamente cheia. Tente novamente quando um build terminar.")
    con.execute("INSERT INTO jobs(id,status,created,message) VALUES(?,?,?,?)",
                (job_id, "queued", time.time(), "Projeto recebido e validado."))
    con.commit()
    con.close()
    threading.Thread(target=worker, args=(job_id, project), daemon=True).start()
    return {"id": job_id, "status": "queued", "poll": f"/v1/builds/{job_id}"}


@app.get("/v1/builds/{job_id}")
def get_build(job_id: str, authorization: str | None = Header(default=None)):
    authenticate(authorization)
    con = db()
    row = con.execute("SELECT id,status,created,finished,message,sha256 FROM jobs WHERE id=?", (job_id,)).fetchone()
    con.close()
    if row is None:
        raise HTTPException(404, "Build não encontrado.")
    return dict(row)


@app.get("/v1/builds/{job_id}/artifact")
def get_artifact(job_id: str, authorization: str | None = Header(default=None)):
    authenticate(authorization)
    con = db()
    row = con.execute("SELECT status,artifact FROM jobs WHERE id=?", (job_id,)).fetchone()
    con.close()
    if row is None or row["status"] != "succeeded" or not row["artifact"]:
        raise HTTPException(404, "APK ainda não está disponível.")
    path = Path(row["artifact"])
    if not path.is_file():
        raise HTTPException(410, "Artefato expirado ou removido.")
    return FileResponse(path, media_type="application/vnd.android.package-archive", filename="compilatudo-debug.apk")
