# SPDX-License-Identifier: GPL-3.0-or-later
"""Write an original, uncompressed Mobipocket book for offline smoke tests."""
from struct import pack, pack_into
from pathlib import Path
import sys

title = b'InkDroid Field Notes'
pages = []
for i in range(1, 49):
    pages.append(f'<h1>Field note {i}</h1><p>InkDroid on Pixel 6</p>'
                 f'<p>This is chapter {i} of a local test book. '
                 'Follow the path past the pines and down to the river. '
                 'The water carries a scattering of yellow leaves.</p>')
body = ('<html><body>' + '<mbp:pagebreak/>'.join(pages) + '</body></html>').encode()
chunks = [body[i:i + 4096] for i in range(0, len(body), 4096)]
header = bytearray(248)
pack_into('>4sIIIII', header, 0, b'MOBI', len(header), 2, 65001, 12345, 6)
header[24:64] = b'\xff' * 40
pack_into('>I', header, 64, len(chunks) + 1)
pack_into('>III', header, 68, 16 + len(header), len(title), 9)
pack_into('>II', header, 88, 6, 0xffffffff)
pack_into('>II', header, 152, 0xffffffff, 0)
pack_into('>HH', header, 176, 1, len(chunks))
for offset in (96, 100, 104, 108, 184, 192, 200, 208, 228, 232, 236, 240, 244):
    pack_into('>I', header, offset, 0xffffffff)
palm = pack('>HHIHHI', 1, 0, len(body), len(chunks), 4096, 0)
records = [palm + header + title + bytes(1024)] + chunks + [b'\xe9\x8e\r\n']
db = bytearray(78)
db[:len(title)] = title
pack_into('>8sIIH', db, 60, b'BOOKMOBI', 2 * len(records), 0, len(records))
offset = 80 + len(records) * 8
for n, data in enumerate(records):
    db.extend(pack('>II', offset, n * 2))
    offset += len(data)
Path(sys.argv[1]).write_bytes(db + bytes(2) + b''.join(records))
