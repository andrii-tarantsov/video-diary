#!/usr/bin/env python3
"""Generates the concept sketches of the recording screen with Gemini. Usage: generate.py PROJECT_ID [A B C]."""
import base64, json, pathlib, subprocess, sys, urllib.error, urllib.request

HERE = pathlib.Path(__file__).resolve().parent
COMMON = (
    "UI concept of a smartphone video-diary recording screen, vertical 9:16, flat straight-on screenshot, no hands, "
    "no phone mockup around it. A live front-camera picture of a fictional adult talking to the camera in a dim room "
    "fills the screen. Over it, a functional futuristic instrument interface in cyan with amber accents, thin sharp "
    "lines, small monospace type, soft glow; the face stays clear of any element. It shows exactly these readouts, "
    "spelled exactly: 'REC 00:42', 'LOG 0042', '22.12.2026 22:30', '38.7223 N  9.1393 W', 'LISBOA', 'HDG 214', "
    "'BAT 86%', 'FRONT CAM'. A large live voice waveform bar made of many vertical segments of different heights sits "
    "above the controls. Controls at the bottom: a big round stop button, a pause button, a camera switch button. "
    "Original design, no logos, no brand names, no other text. ")
VARIANTS = {
    "A": "Style: a transparent glass heads-up display. Curved holographic arcs, corner brackets, a thin reticle around "
         "the head, a compass tape at the top, a small artificial horizon; the camera picture is visible everywhere.",
    "B": "Style: the screen is a rugged handheld field recorder of a space expedition: a narrow machined metal bezel "
         "with screws, side indicator lamps and engraved tick scales, the camera picture in a glass viewport, "
         "instrument panels below it with segmented meters.",
    "C": "Style: a personal research log station: translucent side panels with a vertical voice level meter, a small "
         "radar-like location map disc, a timeline ruler of the recording, thin connector lines, scan lines.",
}

project = sys.argv[1]
url = (f"https://aiplatform.googleapis.com/v1/projects/{project}/locations/global/publishers/google/models/"
       "gemini-nano-banana-3:generateContent")
token = subprocess.check_output(["gcloud", "auth", "print-access-token"], text=True).strip()
for name in sys.argv[2:] or VARIANTS:
    body = {"contents": [{"role": "user", "parts": [{"text": COMMON + VARIANTS[name]}]}],
            "generationConfig": {"responseModalities": ["TEXT", "IMAGE"],
                                 "imageConfig": {"aspectRatio": "9:16", "imageSize": "2K"}}}
    request = urllib.request.Request(url, json.dumps(body).encode(),
                                     {"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
    try:
        answer = json.load(urllib.request.urlopen(request, timeout=600))
    except urllib.error.HTTPError as error:
        sys.exit(f"HTTP {error.code}: {error.read().decode()[:1500]}")
    images = [p["inlineData"] for c in answer.get("candidates", []) for p in c.get("content", {}).get("parts", [])
              if "inlineData" in p and not p.get("thought")]
    if not images:
        sys.exit(f"No image in the answer: {json.dumps(answer)[:1500]}")
    path = HERE / "originals" / f"{name}.jpg"
    path.write_bytes(base64.b64decode(images[-1]["data"]))
    subprocess.run(["sips", "-Z", "1600", "-s", "format", "jpeg", str(path), "--out", str(HERE / f"{name}.jpg")],
                   check=True, stdout=subprocess.DEVNULL)
    print(name, "done")
