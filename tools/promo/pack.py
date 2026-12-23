#!/usr/bin/env python3
"""Turns each take (single pictures with the moment each was taken) into one very sharp video and a list of moments. pack.py film-out"""
import glob, os, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
r = sys.argv[1]
for d in sorted(glob.glob(r + '/film/*/')):
    n = os.path.basename(d[:-1]); fs = sorted(glob.glob(d + '*.webp'))
    if not fs: continue
    def one(f): subprocess.run(['dwebp', '-quiet', '-ppm', f, '-o', f[:-4] + 'ppm'], check=True); os.remove(f)
    with ThreadPoolExecutor(4) as x: list(x.map(one, fs))
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-framerate', '60', '-i', d + '%05d.ppm', '-c:v', 'libx264', '-preset', 'medium', '-crf', '6', '-pix_fmt', 'yuv444p', '-color_range', 'pc', '-vf', 'scale=out_color_matrix=bt709:out_range=pc', '-g', '10', f'{r}/{n}.mp4'], check=True)
    os.rename(d + 'log.txt', f'{r}/{n}.log')
    for f in glob.glob(d + '*'): os.remove(f)
    print(n, len(fs), os.path.getsize(f'{r}/{n}.mp4') // 1024, 'KB')
