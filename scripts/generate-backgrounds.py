#!/usr/bin/env python3
"""Generates the cockpit backgrounds with Gemini on Vertex AI.

Usage: generate-backgrounds.py PROJECT_ID [1 2 3]. Needs a gcloud sign-in; every image is billed to the project.
The prompts are read from docs/design/cockpit/prompts.md. The first image is sent along with the others,
so that all of them show the same cockpit.
"""
import base64, json, pathlib, re, subprocess, sys, urllib.error, urllib.request

MODEL = "gemini-nano-banana-3"
ROOT = pathlib.Path(__file__).resolve().parent.parent / "docs/design/cockpit"
NAMES = ["hyperspace", "planet", "frame"]

project = sys.argv[1]
chosen = [int(a) for a in sys.argv[2:]] or [1, 2, 3]
prompts = re.findall(r"```text\n(.*?)\n```", (ROOT / "prompts.md").read_text(), re.S)
url = (f"https://aiplatform.googleapis.com/v1/projects/{project}/locations/global/"
       f"publishers/google/models/{MODEL}:generateContent")
token = subprocess.check_output(["gcloud", "auth", "print-access-token"], text=True).strip()
out = ROOT / "backgrounds"
(out / "originals").mkdir(parents=True, exist_ok=True)

for number in chosen:
    parts = [{"text": prompts[number - 1].replace("9:20 portrait, at least 1440x3200", "9:16 portrait")}]
    first = next((out / "originals").glob(f"1-{NAMES[0]}.*"), None)
    if number > 1 and first:
        mime = "image/png" if first.suffix == ".png" else "image/jpeg"
        parts.insert(0, {"inlineData": {"mimeType": mime, "data": base64.b64encode(first.read_bytes()).decode()}})
        parts[1]["text"] = "Keep exactly the same cockpit as in this image and change only the window view. " + parts[1]["text"]
    body = {"contents": [{"role": "user", "parts": parts}],
            "generationConfig": {"responseModalities": ["TEXT", "IMAGE"],
                                 "imageConfig": {"aspectRatio": "9:16", "imageSize": "4K"}}}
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
    suffix = "png" if images[-1]["mimeType"] == "image/png" else "jpg"
    path = out / "originals" / f"{number}-{NAMES[number - 1]}.{suffix}"
    path.write_bytes(base64.b64decode(images[-1]["data"]))
    print(path, path.stat().st_size, answer.get("usageMetadata", {}).get("candidatesTokenCount"))
