#!/usr/bin/env python3
"""Turns each take (single pictures with the moment each was taken) into one very sharp video and a list of moments. pack.py film-out"""
import glob, os, subprocess, sys
r = sys.argv[1]
for d in sorted(glob.glob(r + '/film/*/')):
    n = os.path.basename(d[:-1]); fs = sorted(glob.glob(d + '*.raw'))
    if not fs: continue
    w, h = open(d + 'log.txt').readline().split()[3:5]
    p = subprocess.Popen(['ffmpeg', '-v', 'error', '-y', '-f', 'rawvideo', '-pix_fmt', 'rgba', '-s', f'{w}x{h}', '-framerate', '60', '-i', '-', '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '5', '-pix_fmt', 'yuv444p', '-color_range', 'pc', '-vf', 'scale=out_color_matrix=bt709:out_range=pc', '-g', '10', f'{r}/{n}.mp4'], stdin=subprocess.PIPE)
    for f in fs:
        with open(f, 'rb') as x: p.stdin.write(x.read())
        os.remove(f)
    p.stdin.close(); p.wait(); os.rename(d + 'log.txt', f'{r}/{n}.log'); print(n, len(fs), os.path.getsize(f'{r}/{n}.mp4') // 1024, 'KB')
