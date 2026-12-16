"""Exercise native POV hands, camera and HUD in an actual vanilla/Iris world."""
import argparse
import array
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

from check_java_fixture import run_fixture


def installed_shader_pack(folder):
    """Newest stock Complementary Reimagined zip in the folder, for when no pack was named."""
    packs = []
    for path in folder.glob("*.zip"):
        match = re.fullmatch(r"ComplementaryReimagined_r([0-9.]+)\.zip", path.name)
        if match:
            packs.append((tuple(map(int, match[1].split("."))), path.name))
    if not packs:
        raise SystemExit(f"No Complementary Reimagined zip in {folder}; name a pack in BBS_POV_SHADER_PACK")
    return max(packs)[1]


def verify_editor_export(folder):
    movie = Path((folder / "editor-video.txt").read_text(encoding="utf-8"))
    frames = int((folder / "editor-frames.txt").read_text(encoding="utf-8"))
    encoder = Path((folder / "editor-encoder.txt").read_text(encoding="utf-8"))
    probe = encoder.with_name("ffprobe.exe" if os.name == "nt" else "ffprobe")
    if not probe.is_file():
        probe = shutil.which("ffprobe") or str(probe)
    output = subprocess.check_output([str(probe), "-v", "error", "-count_frames", "-show_streams",
                                      "-of", "json", str(movie)], text=True)
    streams = json.loads(output)["streams"]
    video = next(stream for stream in streams if stream["codec_type"] == "video")
    audio = next(stream for stream in streams if stream["codec_type"] == "audio")
    if (video["codec_name"], video["width"], video["height"], int(video["nb_read_frames"]), video["r_frame_rate"]) != ("h264", 1280, 720, frames, "20/1"):
        raise SystemExit(f"Film editor video mismatch: {video}")
    if frames != 20 or audio["codec_name"] != "aac" or int(audio["sample_rate"]) != 48000 or abs(float(audio["duration"]) - 1) > 0.05:
        raise SystemExit(f"Film editor audio duration/format mismatch: {audio}, frames={frames}")
    pcm = subprocess.check_output([str(encoder), "-v", "error", "-i", str(movie), "-vn", "-f", "f32le",
                                   "-acodec", "pcm_f32le", "-ac", "1", "-ar", "48000", "-"])
    samples = array.array("f")
    samples.frombytes(pcm)
    if sys.byteorder != "little":
        samples.byteswap()

    def amplitude(frequency, start, end):
        begin, finish = int(start * 48000), int(end * 48000)
        real = sum(samples[i] * math.cos(i * frequency * 2 * math.pi / 48000) for i in range(begin, finish))
        imag = sum(samples[i] * math.sin(i * frequency * 2 * math.pi / 48000) for i in range(begin, finish))
        return 2 * math.hypot(real, imag) / (finish - begin)

    early_main, late_main = amplitude(440, 0.1, 0.35), amplitude(440, 0.65, 0.9)
    early_second, late_second = amplitude(880, 0.1, 0.35), amplitude(880, 0.65, 0.9)
    if not (0.035 < early_main < 0.065 and 0.035 < late_main < 0.065 and early_second < 0.004 and 0.075 < late_second < 0.125):
        raise SystemExit(f"Film editor clip mixing/offset/volume mismatch: {early_main=}, {late_main=}, {early_second=}, {late_second=}")
    subprocess.run([str(encoder), "-v", "error", "-y", "-i", str(movie), "-frames:v", "1",
                    str(folder / "editor-encoded-frame.png")], check=True)
    print(f"PASS: actual Film editor H.264/AAC export, {frames} frames, native clip offsets and volumes: {early_main:.4f}/{late_main:.4f}, {early_second:.4f}/{late_second:.4f}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--client", action="store_true", help="Run the check in Minecraft instead of only compiling it")
    parser.add_argument("--encode", action="store_true", help="Exercise the native video shortcut and verify the encoded stream with ffprobe")
    parser.add_argument("--game-audio", action="store_true", help="Include native loopback audio and verify its signal and film-time duration (implies --encode)")
    parser.add_argument("--editor-export", action="store_true", help="Exercise the actual Film editor video button and verify overlapping audio-clip mixing")
    args = parser.parse_args()
    args.encode = args.encode or args.game_audio
    result = Path(__file__).resolve().parents[1] / "build/PovWorldClientCheck/result.txt"
    result.parent.mkdir(parents=True, exist_ok=True)
    result.unlink(missing_ok=True)
    os.environ["BBS_POV_CHECK_RESULT"] = str(result)
    os.environ["BBS_POV_CHECK_ENCODE"] = "1" if args.encode else "0"
    os.environ["BBS_POV_CHECK_GAME_AUDIO"] = "1" if args.game_audio else "0"
    os.environ["BBS_POV_CHECK_EDITOR_EXPORT"] = "1" if args.editor_export else "0"
    if args.editor_export:
        for name in ("editor-video.txt", "editor-frames.txt", "editor-encoder.txt"):
            (result.parent / name).unlink(missing_ok=True)
    if args.encode:
        for name in ("encoded-video.txt", "encoded-frames.txt", "encoded-encoder.txt"):
            (result.parent / name).unlink(missing_ok=True)
    if not os.environ.get("BBS_POV_SHADER_PACK"):
        os.environ["BBS_POV_SHADER_PACK"] = installed_shader_pack(result.parents[2] / "run/shaderpacks")
    run_fixture("PovWorldClientCheck", True)
    if not result.is_file() or result.read_text(encoding="utf-8") != "PASS":
        raise SystemExit("POV world fixture failed or did not finish; inspect the client log")
    if args.editor_export:
        verify_editor_export(result.parent)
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
        if args.game_audio:
            audio_output = subprocess.check_output([str(probe), "-v", "error", "-select_streams", "a:0", "-show_entries",
                                                    "stream=codec_name,sample_rate,channels,duration", "-of", "json", str(movie)], text=True)
            audio = json.loads(audio_output)["streams"][0]
            if (audio["codec_name"], int(audio["sample_rate"]), audio["channels"]) != ("aac", 48000, 2):
                raise SystemExit(f"Encoded native audio format mismatch: {audio}")
            if abs(float(audio["duration"]) - frames / 20) > 0.05:
                raise SystemExit(f"Native audio duration drifted from {frames / 20} seconds: {audio}")
            pcm = subprocess.check_output([str(encoder), "-v", "error", "-i", str(movie), "-vn", "-f", "f32le",
                                           "-acodec", "pcm_f32le", "-ac", "2", "-ar", "48000", "-"])
            samples = array.array("f")
            samples.frombytes(pcm)
            if sys.byteorder != "little":
                samples.byteswap()
            rms = math.sqrt(sum(value * value for value in samples) / max(1, len(samples)))
            if not math.isfinite(rms) or rms < 0.0001:
                raise SystemExit(f"Native loopback audio is silent or invalid: RMS={rms}")
            print(f"PASS: native F4 loopback AAC, 48 kHz stereo, {audio['duration']} seconds, RMS={rms:.6f}, audio device restored")
