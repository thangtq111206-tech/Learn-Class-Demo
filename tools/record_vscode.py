"""Record only a selected VS Code window, with no microphone or system audio."""
from pathlib import Path
import argparse
import subprocess
import imageio_ffmpeg

parser = argparse.ArgumentParser()
parser.add_argument('--window', required=True, type=int, help='Existing VS Code HWND')
parser.add_argument('--seconds', type=int, default=120)
parser.add_argument('--region', nargs=4, type=int, metavar=('X', 'Y', 'WIDTH', 'HEIGHT'),
                    help='Visible window bounds, for apps whose GDI window capture is blank')
parser.add_argument('--output', default='artifacts/LearnClass_JDBC_demo_2phut.mp4')
args = parser.parse_args()
root = Path(__file__).resolve().parents[1]
output = (root / args.output).resolve()
if not output.is_relative_to(root / 'artifacts'):
    raise SystemExit('Choose an output inside this project artifacts/ directory.')
output.parent.mkdir(parents=True, exist_ok=True)
capture = ['-i', f'hwnd={args.window}']
if args.region:
    x, y, width, height = args.region
    capture = ['-offset_x', str(x), '-offset_y', str(y),
               '-video_size', f'{width}x{height}', '-i', 'desktop']
command = [imageio_ffmpeg.get_ffmpeg_exe(), '-hide_banner', '-y',
           '-f', 'gdigrab', '-framerate', '15', '-draw_mouse', '1', *capture,
           '-t', str(args.seconds), '-an',
           '-vf', 'scale=trunc(iw/2)*2:trunc(ih/2)*2',
           '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '18',
           '-pix_fmt', 'yuv420p', '-movflags', '+faststart', str(output)]
log = output.with_suffix('.recording.log')
print(f'Recording VS Code for {args.seconds}s -> {output}', flush=True)
with log.open('w', encoding='utf-8') as stream:
    result = subprocess.run(command, cwd=root, stdout=stream, stderr=stream)
if result.returncode:
    raise SystemExit(f'Recording failed; see {log}')
print(f'Saved {output} ({output.stat().st_size:,} bytes)', flush=True)
