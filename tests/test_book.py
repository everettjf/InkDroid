# SPDX-License-Identifier: GPL-3.0-or-later
"""Check the sample book that ships in the mobile APK."""
import struct
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


class SampleBookTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        generator = Path(__file__).resolve().parents[1] / "native/book.py"
        with tempfile.TemporaryDirectory() as folder:
            book = Path(folder) / "sample.azw"
            subprocess.run([sys.executable, generator, book], check=True)
            cls.data = book.read_bytes()
        count, = struct.unpack_from(">H", cls.data, 76)
        cls.offsets = [struct.unpack_from(">I", cls.data, 78 + 8*i)[0] for i in range(count)]

    def test_offline_library_metadata(self):
        self.assertEqual(self.data[60:68], b"BOOKMOBI")
        first, end = self.offsets[:2]
        header = self.data[first:end]
        self.assertEqual(header[12:14], bytes(2))  # No encryption
        self.assertEqual(header[16:20], b"MOBI")
        self.assertIn(struct.unpack_from(">I", header, 36)[0], (6, 7))
        pos, size = struct.unpack_from(">II", header, 84)
        self.assertEqual(header[pos:pos+size], b"InkDroid Field Notes")

    def test_page_turn_fixture(self):
        self.assertEqual(self.offsets, sorted(set(self.offsets)))
        length, count = struct.unpack_from(">IH", self.data, self.offsets[0]+4)
        body = self.data[self.offsets[1]:self.offsets[count+1]]
        self.assertEqual(len(body), length)
        pages = body.split(b"<mbp:pagebreak/>")
        self.assertGreaterEqual(len(pages), 5)
        for number, page in enumerate(pages, 1):
            self.assertIn(f"<h1>Field note {number}</h1>".encode(), page)
