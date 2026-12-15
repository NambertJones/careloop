# CareLoop

**The doctor speaks, approves and shares. The patient understands, follows and can repeat it back.**

Patients forget much of what a doctor tells them, often before they reach home. CareLoop turns a short consultation into a care plan in the patient's own language, then checks that it was understood. The AI runs on the phone.

Built for the iQOO Builders Cup, HealthTech track. Prototype, not a certified medical device. All names and cases shown are made up.

## How it works

1. **Doctor speaks or types** in Tamil, Hindi, English or a mix. The phone drafts the prescription.
2. **Doctor checks and approves.** Anything not said is flagged, never guessed. Nothing is shared without approval.
3. **One tap shares it** by link or QR code, with a separate one-time code each for the patient, pharmacy, nurse and caregiver. Pharmacy and nurse need only a browser.
4. **Patient gets a care plan** with large icons, read aloud, and dose reminders.
5. **Camera checks the strip** and warns about a wrong medicine, wrong strength or the same medicine under another brand.
6. **Patient explains it back.** If the answer is wrong, the app repeats the right instruction.
7. **Caregiver is alerted** when a dose is missed, and the doctor sees it too.

![Doctor: draft, misheard medicine, live status](docs/screens/doctor.png)
![Patient: care plan with reminder, duplicate strip warning, teach-back](docs/screens/patient.png)

## AI on the phone

| Job | Runs on the phone with |
|---|---|
| Speech to text | Whisper (tiny for English; small, tuned for Tamil and Hindi), 8-bit, sherpa-onnx |
| Filling gaps in the draft | Gemma 4 E2B on LiteRT-LM, GPU first, then CPU |
| Reading strips and QR codes | ML Kit with CameraX |
| Reading aloud | The phone's own voices |

Rules check everything the AI produces. A value the AI suggests is kept only if the doctor's words contain it. If a medicine name is misheard, the app shows similar names and the doctor picks one. Patient instructions come from fixed wording, not from the AI.

**Settings > Speed on this phone** shows the time of each AI step, tokens per second, memory use and heat.

## Privacy

Audio stays in memory and is dropped once it becomes text. The phone encrypts a prescription before sharing it, and the key travels in the part of the link that browsers don't send to the server, so the server cannot read it. Links expire, codes work once, and every opening is logged.

## Status, 15 December 2026

| Part | State |
|---|---|
| Typed notes, review, approve, share | Works on an Android 14 emulator |
| Pharmacy status reaching the doctor live, access log | Works between the emulator and a browser on one computer |
| Nurse page | Works in a browser |
| Care plan, reminders, strip check, teach-back (typed), caregiver alert | Works on the emulator, in Tamil |
| English speech | Runs inside the app. With computer-made voices, timings came through well but medicine names were often misheard, which is why the doctor is asked |
| Tamil and Hindi speech | Run inside the app on the emulator, with the phone's own Tamil and Hindi voices as the speaker. Medicine, dose and food words came through, but the text stopped partway in both languages (cause not yet found). Not tested with real speakers or the microphone |
| Gemma drafting | In the app, not yet run: the 2.5 GB download was too slow on this connection. Without it the rules make the draft |
| Real phone, microphone, battery and speed figures | Not yet tested |
| Tamil and Hindi wording | Needs review by fluent speakers |
| Public link server | Not yet hosted |

## Next steps

**Before the prototype round (Dec 16 to 20)**
- Test on a real Android phone, ideally an iQOO: microphone recording, speech speed, battery and heat. The Speed screen gives the figures.
- Download Gemma inside the app and test AI drafting. Compare the draft with and without it, and add the figures to the README. Try the speed options in LiteRT-LM (GPU, NPU, speculative decoding).
- Find why the Tamil and Hindi text stops partway. It happens when the phone's own voice speaks to the models. Check whether the audio, the model or the decoding settings cut it, then test again with real speakers.
- Host the link server online over https so pharmacy, nurse and caregiver links open from other devices. Links now point at this computer.
- Try the nurse page in a browser on a phone, and scan the doctor's QR code with another phone. Neither has been tested on a device.
- Test the missed-dose alert with the caregiver's phone closed. Android may delay background checks.
- Ask a fluent Tamil and Hindi speaker to check the patient wording.

**After that**
- Record a Tamil and Hindi dictation sample set to measure how often medicine names are misheard, and tune the medicine list and the "did you say?" choices.
- Offer a larger English speech model if medicine names are still often wrong.
- Pharmacy substitutes: show the suggested substitute to the doctor and patient.
- Connect it to clinic software, and add SMS or WhatsApp for sending codes.
- Legal and clinical review (see [business case](docs/BUSINESS.md)), then a trial with consenting clinics.

## Accounts and care groups (web portal)

Open `/app` on the server. Roles: doctor, patient, pharmacy, nurse, caregiver. Only a verified doctor creates a care group and invites each person into a role slot; every invite works once, expires, and only fits the role it was made for. The doctor dictates or types, ticks patient consent, reviews a printable A4 prescription and approves; each role then sees and records only its own part. The group key lives in the invite link's `#fragment`, so the server stores ciphertext only.

Illustrations: generated with Google Flow (AI images) and cropped; used on the welcome and sign-up screens.
The iQOO wordmark (copied from iqoo.com) is a trademark of its owner. It appears only as "iQOO Builders Cup" to credit the hackathon, not as CareLoop's own logo.

Prototype limits: no SMS (login code is `123456`), doctors are auto-verified unless `CARELOOP_DEMO=0`, and the Android app does not have these screens yet. Code: `server/auth.py`, `groups.py`, `prescriptions.py`, `web/portal/`. Tests: `python -m pytest`.

## Run it

Needs JDK 21, the Android SDK, Python 3 and Git Bash. Downloads stay inside this folder and out of Git.

```bash
bash scripts/download_assets.sh           # speech engine and models, about 3.4 GB
source scripts/env.sh
cd server && pip install -r requirements.txt && python -m uvicorn app:app --port 8000
cd mobile && ./gradlew :core:test :app:assembleDebug -PcareloopServer=https://your-server
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Models can be downloaded inside the app, or copied with
`adb push .downloads/models/en /sdcard/Android/data/com.careloop.app/files/models/` after opening the app once.

More: [how it is built](docs/ARCHITECTURE.md), [business case](docs/BUSINESS.md).
