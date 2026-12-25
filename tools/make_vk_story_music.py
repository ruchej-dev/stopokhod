#!/usr/bin/env python3
"""Synthesize a quiet background track for the VK Stories clip and mux it in.

The sound is deliberately plain: a soft felt-piano motif over a warm low-passed
pad, 76 BPM, no percussion, no bright leads, everything low-passed so it sits
behind the video instead of competing with it. Chords change on the slide
transitions of tools/make_vk_story.py.

Usage (from the repository root, after make_vk_story.py):

    python3 tools/make_vk_story_music.py

Outputs:
    docs/play/vk/story-music.wav             — standalone audio (for listening)
    docs/play/vk/stopokhod-story-music.mp4   — video + this track (AAC stereo)
"""
from __future__ import annotations

import subprocess
import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "docs" / "play" / "vk"
SILENT_VIDEO = OUT_DIR / "stopokhod-story.mp4"
OUT_WAV = OUT_DIR / "story-music.wav"
OUT_VIDEO = OUT_DIR / "stopokhod-story-music.mp4"

SR = 44100
DURATION = 14.56

# Slide transitions from make_vk_story.py, so chord changes land on cuts.
CHORD_CHANGES = [0.0, 3.18, 5.88, 8.58, 11.28]

# Am7, Fmaj7, Cmaj7, Em7, Am — soft, unresolved, nothing "commercial".
CHORDS = [
    ("Am", [45, 52, 57, 60, 64]),   # A2 E3 A3 C4 E4
    ("Fmaj7", [41, 48, 53, 57, 60]),  # F2 C3 F3 A3 C4
    ("Cmaj7", [48, 55, 60, 64, 71]),  # C3 G3 C4 E4 B4
    ("Em7", [40, 47, 52, 55, 59]),   # E2 B2 E3 G3 B3
    ("Am", [45, 52, 57, 60, 64]),    # A2 E3 A3 C4 E4
]

# Sparse piano motif per chord: (offset s, midi note, velocity).
MOTIFS = [
    [(0.30, 69, 0.32), (0.95, 64, 0.26), (1.60, 60, 0.24), (2.35, 69, 0.22)],
    [(0.00, 65, 0.30), (0.55, 69, 0.26), (1.20, 64, 0.24), (1.90, 72, 0.20)],
    [(0.00, 64, 0.30), (0.55, 67, 0.26), (1.20, 71, 0.21), (1.90, 60, 0.22)],
    [(0.00, 67, 0.28), (0.55, 71, 0.22), (1.20, 64, 0.26), (1.90, 62, 0.22)],
    [(0.00, 69, 0.30), (0.60, 64, 0.26), (1.35, 60, 0.24), (2.10, 57, 0.22)],
]


def hz(midi: float) -> float:
    return 440.0 * 2.0 ** ((midi - 69) / 12.0)


def add(buffer: np.ndarray, start: float, signal: np.ndarray) -> None:
    i = int(round(start * SR))
    if i >= buffer.shape[0]:
        return
    n = min(len(signal), buffer.shape[0] - i)
    buffer[i : i + n] += signal[:n]


def piano_note(freq: float, amp: float, rng: np.random.Generator | None = None) -> np.ndarray:
    """Soft felt-piano voice: rounded attack, gentle decay, warm low harmonics.

    Felt pianos have softer highs than a grand, but the upper partials still
    carry the articulation — without them the note reads as a plain sine hum.
    """
    dur = 2.4
    t = np.arange(int(SR * dur)) / SR
    env = (1.0 - np.exp(-t * 140.0)) * np.exp(-t * 2.1)
    detune = 1.0 + 0.0012 * np.sin(2 * np.pi * 0.31 * t)
    # (harmonic, amplitude, extra decay); slight inharmonicity like a real string.
    partials = [
        (1, 1.0, 0.0),
        (2, 0.62, 0.8),
        (3, 0.34, 1.6),
        (4, 0.19, 2.6),
        (5, 0.10, 3.8),
        (6, 0.05, 5.0),
    ]
    body = np.zeros_like(t)
    for k, level, extra in partials:
        f = freq * k * (1.0 + 0.00035 * k * k)
        body += level * np.sin(2 * np.pi * f * t) * np.exp(-t * extra)
    body += 0.05 * np.sin(2 * np.pi * freq * detune * t)

    # Soft hammer/felt thud at the onset (low-passed noise burst).
    if rng is not None:
        thud = rng.standard_normal(len(t))
        thud = np.convolve(thud, np.ones(48) / 48.0, mode="same")
        body += 0.9 * thud * np.exp(-t * 85.0) * 0.12
    return (amp * env * body).astype(np.float32)


def pad_note(freq: float, amp: float, dur: float) -> np.ndarray:
    """Slow-attack pad tone, slightly detuned, sits under the piano."""
    t = np.arange(int(SR * dur)) / SR
    attack = np.clip(t / 1.1, 0, 1) ** 1.5
    release = np.clip((dur - t) / 1.4, 0, 1) ** 1.5
    env = attack * release
    tone = (
        np.sin(2 * np.pi * freq * t)
        + 0.5 * np.sin(2 * np.pi * freq * 1.004 * t + 0.7)
        + 0.35 * np.sin(2 * np.pi * freq * 0.997 * t + 1.9)
    )
    return (amp * env * tone).astype(np.float32)


def low_pass(signal: np.ndarray, cutoff: float, order: int = 4) -> np.ndarray:
    """Zero-phase FFT low-pass with a smooth Butterworth-like magnitude slope."""
    freqs = np.fft.rfftfreq(signal.shape[0], d=1.0 / SR)
    gain = 1.0 / np.sqrt(1.0 + (freqs / cutoff) ** (2 * order))
    spectrum = np.fft.rfft(signal, axis=0)
    if signal.ndim == 2:
        gain = gain[:, None]
    return np.fft.irfft(spectrum * gain, n=signal.shape[0], axis=0).astype(np.float32)


def reverb_ir(seconds: float, decay: float, rng: np.random.Generator) -> np.ndarray:
    """Unit-energy noise tail: a wet level of 0.17 really means 17% amplitude."""
    t = np.arange(int(SR * seconds)) / SR
    ir = rng.standard_normal(len(t)) * np.exp(-t * decay)
    ir = low_pass(ir.astype(np.float32), 2600.0, order=2)
    return (ir / max(float(np.sqrt(np.sum(ir**2))), 1e-9)).astype(np.float32)


def convolve(signal: np.ndarray, ir: np.ndarray) -> np.ndarray:
    n = signal.shape[0] + ir.shape[0] - 1
    size = 1 << int(np.ceil(np.log2(n)))
    out = np.fft.irfft(np.fft.rfft(signal, size) * np.fft.rfft(ir, size), size)
    return out[: signal.shape[0]].astype(np.float32)


def build_track() -> np.ndarray:
    rng = np.random.default_rng(20240617)
    note_rng = np.random.default_rng(481516)
    total = int(SR * DURATION)
    piano = np.zeros(total, dtype=np.float32)
    pad = np.zeros(total, dtype=np.float32)
    bass = np.zeros(total, dtype=np.float32)

    for i, ((_name, chord), change) in enumerate(zip(CHORDS, CHORD_CHANGES)):
        section_end = CHORD_CHANGES[i + 1] if i + 1 < len(CHORD_CHANGES) else DURATION
        section_len = section_end - change

        # Pad: chord tones an octave down from the motif register.
        for midi in chord[1:]:
            add(pad, change, pad_note(hz(midi), 0.034, section_len + 1.2) * 0.9)

        # Soft sine bass on the root.
        t = np.arange(int(SR * section_len)) / SR
        root = chord[0] + 12
        b_env = (1.0 - np.exp(-t * 6.0)) * np.clip((section_len - t) / 0.9, 0, 1)
        add(bass, change, (0.16 * b_env * np.sin(2 * np.pi * hz(root) * t)).astype(np.float32))

        # Sparse piano motif.
        for offset, midi, vel in MOTIFS[i]:
            note = piano_note(hz(midi), vel, note_rng)
            add(piano, change + offset, note)
            # A quiet octave-below double keeps the line soft on phone speakers.
            add(piano, change + offset + 0.012, piano_note(hz(midi - 12), vel * 0.35))

    pad = low_pass(pad, 1150.0, order=2)
    bass = low_pass(bass, 320.0, order=2)
    # Keep the felt-piano attack readable: cut the brightness, not the presence.
    piano = low_pass(piano, 5200.0, order=2)

    stereo = np.zeros((total, 2), dtype=np.float32)
    centre = piano + pad * 0.85 + bass * 0.8
    stereo[:, 0] += centre
    stereo[:, 1] += centre

    # One shared room, slightly offset on the right for a natural stereo image
    # (independent noise responses would leave the mix nearly mono-incompatible).
    room = reverb_ir(1.5, 3.2, rng)
    wet_l = convolve(centre, room)
    wet_r = convolve(centre, np.roll(room, int(0.009 * SR)))
    stereo[:, 0] += 0.17 * wet_l
    stereo[:, 1] += 0.17 * wet_r

    # Barely audible tape hiss to glue the synth into a "recording".
    hiss = low_pass(rng.standard_normal(total).astype(np.float32), 1800.0, order=1)
    hiss /= max(float(np.max(np.abs(hiss))), 1e-6)
    stereo[:, 0] += 0.0035 * hiss
    stereo[:, 1] += 0.0035 * np.roll(hiss, 37)

    stereo = low_pass(stereo, 8000.0, order=2)

    # Gentle fades: in over 0.35 s, out over the last 0.9 s.
    env = np.ones(total, dtype=np.float32)
    fade_in = int(0.35 * SR)
    fade_out = int(0.9 * SR)
    env[:fade_in] = np.linspace(0, 1, fade_in) ** 1.5
    env[-fade_out:] = np.linspace(1, 0, fade_out) ** 1.4
    stereo *= env[:, None]

    # Quiet master: peak about -12 dBFS, no limiting needed.
    peak = float(np.max(np.abs(stereo)))
    stereo *= 0.25 / peak
    return stereo


def write_wav(path: Path, stereo: np.ndarray) -> None:
    pcm = np.clip(stereo * 32767.0, -32768, 32767).astype("<i2")
    with wave.open(str(path), "wb") as wav:
        wav.setnchannels(2)
        wav.setsampwidth(2)
        wav.setframerate(SR)
        wav.writeframes(pcm.tobytes())


def main() -> None:
    if not SILENT_VIDEO.exists():
        raise SystemExit("Run tools/make_vk_story.py first: missing " + str(SILENT_VIDEO))

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    stereo = build_track()
    write_wav(OUT_WAV, stereo)

    rms_db = 20 * np.log10(max(float(np.sqrt(np.mean(stereo**2))), 1e-9))
    peak_db = 20 * np.log10(max(float(np.max(np.abs(stereo))), 1e-9))

    command = [
        "ffmpeg",
        "-y",
        "-hide_banner",
        "-loglevel",
        "error",
        "-i",
        str(SILENT_VIDEO),
        "-i",
        str(OUT_WAV),
        "-c:v",
        "copy",
        "-c:a",
        "aac",
        "-b:a",
        "128k",
        "-shortest",
        "-movflags",
        "+faststart",
        str(OUT_VIDEO),
    ]
    subprocess.run(command, check=True)
    print(f"{OUT_WAV.relative_to(ROOT)} — {DURATION:.2f} s, peak {peak_db:.1f} dBFS, rms {rms_db:.1f} dBFS")
    print(f"{OUT_VIDEO.relative_to(ROOT)} — video + track")


if __name__ == "__main__":
    main()
