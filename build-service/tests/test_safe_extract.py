import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.main import safe_extract


class SafeExtractTests(unittest.TestCase):
    def make_zip(self, entries):
        buffer = tempfile.NamedTemporaryFile(suffix=".zip", delete=False)
        buffer.close()
        with zipfile.ZipFile(buffer.name, "w") as archive:
            for name, content in entries:
                archive.writestr(name, content)
        return Path(buffer.name)

    def test_extracts_regular_project(self):
        archive = self.make_zip([("app/build.gradle", "plugins {}"), ("README.md", "hello")])
        with tempfile.TemporaryDirectory() as target:
            total = safe_extract(archive.read_bytes(), Path(target))
            self.assertEqual(total, len("plugins {}hello"))
            self.assertTrue((Path(target) / "app/build.gradle").is_file())
        archive.unlink()

    def test_rejects_parent_traversal(self):
        archive = self.make_zip([("../escape.txt", "bad")])
        with tempfile.TemporaryDirectory() as target:
            with self.assertRaises(ValueError):
                safe_extract(archive.read_bytes(), Path(target))
        archive.unlink()

    def test_rejects_windows_parent_traversal(self):
        archive = self.make_zip([("..\\\\escape.txt", "bad")])
        with tempfile.TemporaryDirectory() as target:
            with self.assertRaises(ValueError):
                safe_extract(archive.read_bytes(), Path(target))
        archive.unlink()

    def test_rejects_absolute_path(self):
        archive = self.make_zip([("/tmp/escape.txt", "bad")])
        with tempfile.TemporaryDirectory() as target:
            with self.assertRaises(ValueError):
                safe_extract(archive.read_bytes(), Path(target))
        archive.unlink()

    def test_rejects_fifo_special_file(self):
        archive = self.make_zip([("pipe", "data")])
        with zipfile.ZipFile(archive, "a") as zf:
            info = zipfile.ZipInfo("fifo")
            info.create_system = 3
            info.external_attr = (0o010644 << 16)
            zf.writestr(info, "")
        with tempfile.TemporaryDirectory() as target:
            with self.assertRaises(ValueError):
                safe_extract(archive.read_bytes(), Path(target))
        archive.unlink()

    def test_rejects_symbolic_link(self):
        archive = self.make_zip([("link", "target")])
        with zipfile.ZipFile(archive, "a") as zf:
            info = zipfile.ZipInfo("symlink")
            info.create_system = 3
            info.external_attr = (0o120777 << 16)
            zf.writestr(info, "../outside")
        with tempfile.TemporaryDirectory() as target:
            with self.assertRaises(ValueError):
                safe_extract(archive.read_bytes(), Path(target))
        archive.unlink()


if __name__ == "__main__":
    unittest.main()
