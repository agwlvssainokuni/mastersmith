#!/usr/bin/env python3
# Copyright 2026 agwlvssainokuni
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""public/favicon.svg から 16・32・48px の PNG を詰めた public/favicon.ico を作る（rsvg-convert を使う）。"""
import os
import struct
import subprocess
import sys

here = os.path.dirname(os.path.abspath(__file__))
public = os.path.join(here, '..', 'public')
svg = os.path.join(public, 'favicon.svg')
sizes = [16, 32, 48]
images = []
for size in sizes:
    png = subprocess.run(['rsvg-convert', '-w', str(size), '-h', str(size), svg], check=True,
                         capture_output=True).stdout
    images.append((size, png))
header = struct.pack('<HHH', 0, 1, len(images))
offset = 6 + 16 * len(images)
entries = b''
data = b''
for size, png in images:
    entries += struct.pack('<BBBBHHII', size % 256, size % 256, 0, 0, 1, 32, len(png), offset + len(data))
    data += png
with open(os.path.join(public, 'favicon.ico'), 'wb') as f:
    f.write(header + entries + data)
print('favicon.ico', len(header + entries + data), 'bytes', file=sys.stderr)
