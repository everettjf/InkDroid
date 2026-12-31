# SPDX-License-Identifier: GPL-3.0-or-later
import io
import struct
import tempfile
import unittest
from pathlib import Path

from tools.pack import copy_sparse, partition


class PackTests(unittest.TestCase):
    def test_partition(self):
        raw = bytearray(2048)
        raw[512:520] = b"EFI PART"
        struct.pack_into("<QII", raw, 512+72, 2, 2, 128)
        entry = 1024+128
        struct.pack_into("<QQ", raw, entry+32, 120, 319)
        raw[entry+56:entry+74] = "userstore".encode("utf-16-le")
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "test.raw"
            path.write_bytes(raw)
            self.assertEqual(partition(path), (120 * 512 + 8192, 320 * 512))
            path.write_bytes(b"bad image")
            with self.assertRaises(ValueError):
                partition(path)

    def test_sparse(self):
        content = bytes(1024 * 1024) + b"book"
        out = io.BytesIO()
        copy_sparse(io.BytesIO(content), out, len(content))
        self.assertEqual(out.getvalue(), content)
        with self.assertRaises(EOFError):
            copy_sparse(io.BytesIO(b""), out, 1)


if __name__ == "__main__":
    unittest.main()
