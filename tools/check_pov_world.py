"""Exercise native POV hands, camera and HUD in an actual vanilla/Iris world."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess

from check_java_fixture import run_fixture

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--encode", action="store_true", help="Exercise the native video shortcut and verify the encoded stream with ffprobe")
    args = parser.parse_args()
    result = Path(__file__).resolve().parents[1] / "build/PovWorldClientCheck/result.txt"
    result.parent.mkdir(parents=True, exist_ok=True)
    result.unlink(missing_ok=True)
    os.environ["BBS_POV_CHECK_RESULT"] = str(result)
    os.environ["BBS_POV_CHECK_ENCODE"] = "1" if args.encode else "0"
    if args.encode:
        for name in ("encoded-video.txt", "encoded-frames.txt", "encoded-encoder.txt"):
            (result.parent / name).unlink(missing_ok=True)
    os.environ.setdefault("BBS_POV_SHADER_PACK", "ComplementaryReimagined_r5.9.3_IRLights")
    run_fixture("PovWorldClientCheck", True)
    if not result.is_file() or result.read_text(encoding="utf-8") != "PASS":
        raise SystemExit("POV world fixture failed or did not finish; inspect the client log")
    if args.encode:
        movie = Path((result.parent / "encoded-video.txt").read_text(encoding="utf-8"))
        frames = int((result.parent / "encoded-frames.txt").read_text(encoding="utf-8"))
        encoder = Path((result.parent / "encoded-encoder.txt").read_text(encoding="utf-8"))
        probe = encoder.with_name("ffprobe.exe" if os.name == "nt" else "ffprobe")
        if not probe.is_file():
            probe = shutil.which("ffprobe") or str(probe)
        output = subprocess.check_output([str(probe), "-v", "error", "-count_frames", "-select_streams", "v:0",
                                          "-show_entries", "stream=codec_name,width,height,nb_read_frames,r_frame_rate",
                                          "-of", "json", str(movie)], text=True)
        stream = json.loads(output)["streams"][0]
        if (stream["codec_name"], stream["width"], stream["height"], int(stream["nb_read_frames"]), stream["r_frame_rate"]) != ("h264", 1280, 720, frames, "20/1"):
            raise SystemExit(f"Encoded POV stream mismatch: {stream}; expected {frames} frames")
        subprocess.run([str(encoder), "-v", "error", "-y", "-i", str(movie), "-frames:v", "1",
                        str(result.parent / "encoded-frame.png")], check=True)
        print(f"PASS: decoded native POV H.264 stream, 1280x720 at 20 FPS, all {frames} frames including the final PBO")
