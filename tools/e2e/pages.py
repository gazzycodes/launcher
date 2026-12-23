"""Says whether the native code in an APK fits phones with 16 KB memory pages: its own segments, and where it lies in the file. pages.py <apk>"""
import struct, sys, zipfile
bad = 0; z = zipfile.ZipFile(sys.argv[1]); raw = open(sys.argv[1], 'rb')
for i in z.infolist():
    if not i.filename.endswith('.so') or '64' not in i.filename.split('/')[1]: continue
    raw.seek(i.header_offset + 26); n, e = struct.unpack('<HH', raw.read(4)); at = i.header_offset + 30 + n + e; b = z.read(i); off, = struct.unpack_from('<Q', b, 32); size, num = struct.unpack_from('<HH', b, 54)
    least = min(struct.unpack_from('<Q', b, off + k * size + 48)[0] for k in range(num) if struct.unpack_from('<I', b, off + k * size)[0] == 1)
    ok = least >= 16384 and (i.compress_type != 0 or at % 16384 == 0); bad += not ok; print('ok' if ok else 'FAIL', i.filename, 'segments', least, 'packed' if i.compress_type else f'at {at % 16384}')
sys.exit(bad > 0)
