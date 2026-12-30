"""Split or attach a public APK signing block. Never reads a private key."""
import base64
import hashlib
import json
import struct
import sys
from pathlib import Path
from zipfile import ZipFile

def digest(data):
    return hashlib.sha256(data).hexdigest()

def layout(path):
    data = Path(path).read_bytes()
    with ZipFile(path) as apk:
        start = apk.start_dir
    end = data.rfind(b'PK\x05\x06')
    if end < start or end+22 != len(data) or struct.unpack_from('<I', data, end+16)[0] != start:
        raise ValueError('Expected standard APK ZIP directory')
    return data, start, end

def apply(data, start, end, block):
    if not block.endswith(b'APK Sig Block 42'):
        raise ValueError('Missing signature')
    return data[:start]+block+data[start:end+16]+struct.pack('<I',start+len(block))+data[end+20:]

mode, unsigned, signed, metadata = sys.argv[1:]
data, start, end = layout(unsigned)
if mode == 'extract':
    target, offset, _ = layout(signed)
    block = target[start:offset]
    if apply(data,start,end,block) != target:
        raise ValueError('Signing changed APK contents')
    spec = dict(unsigned=digest(data), signed=digest(target), block=base64.b64encode(block).decode())
    Path(metadata).write_text(json.dumps(spec,indent=2)+'\n')
elif mode == 'attach':
    spec = json.loads(Path(metadata).read_text())
    if digest(data) != spec['unsigned']:
        raise ValueError('Unexpected unsigned APK')
    output = apply(data,start,end,base64.b64decode(spec['block'],validate=True))
    if digest(output) != spec['signed']:
        raise ValueError('Unexpected final APK')
    Path(signed).write_bytes(output)
else:
    raise ValueError(mode)
