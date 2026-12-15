<div align="center">

<img src="docs/banner.png" alt="CareLoop" width="640">

### The doctor speaks, approves and shares. The patient understands, follows and can repeat it back.
**The AI runs on the phone, so the doctor's words and the patient's voice stay on it.**

<br>

![Android](https://img.shields.io/badge/Android-111111?style=for-the-badge&logo=android&logoColor=FFC400)
![Kotlin](https://img.shields.io/badge/Kotlin-111111?style=for-the-badge&logo=kotlin&logoColor=FFC400)
![Compose](https://img.shields.io/badge/Compose-111111?style=for-the-badge&logo=jetpackcompose&logoColor=FFC400)
![Whisper](https://img.shields.io/badge/Whisper%20on%20device-FFC400?style=for-the-badge&logoColor=111111)
![Gemma](https://img.shields.io/badge/Gemma%204%20on%20device-FFC400?style=for-the-badge&logoColor=111111)
![FastAPI](https://img.shields.io/badge/FastAPI-111111?style=for-the-badge&logo=fastapi&logoColor=FFC400)

**Team LimitLess** · iQOO Builders Cup 2026 · HealthTech · prototype, not a certified medical device. All names and cases shown are made up.

</div>

---

## Why this exists

Patients forget much of what a doctor tells them, often before they reach home. A consultation is short, the instructions are spoken once, and the printed prescription is hard to read. Wrong timing, stopping early and taking two brands of the same medicine follow from that.

Tools that fix part of this stop at the clinic door. Dictation tools write the note and nothing reaches the patient. Reminder apps nag, but nobody checks that the patient understood. Cloud assistants need the consultation audio to leave the room.

|  | Write it | Reach pharmacy and nurse | Patient understands | Caregiver told of a miss | Audio stays on the phone |
|---|:---:|:---:|:---:|:---:|:---:|
| **Dictation tools** | ✅ | ⭕ | ⭕ | ⭕ | ◐ |
| **Reminder apps** | ⭕ | ⭕ | ⭕ | ◐ | ✅ |
| **CareLoop** | ✅ | ✅ | ✅ | ✅ | ✅ |

---

## What it does

### 🎙️ Doctor: speak or type, review, approve

The doctor dictates in Tamil, Hindi, English or a mix, or types. The phone drafts the prescription. **Anything not said is flagged, never guessed**, and nothing is shared without the doctor's approval. If a medicine name is misheard, the app shows similar names and the doctor taps the right one. It never corrects a name on its own.

### 🔗 One tap sharing, no install for pharmacy and nurse

Sharing makes a link and QR code, with a separate one-time code each for the patient, pharmacy, nurse and caregiver. Pharmacy and nurse use only a browser. The pharmacy marks each medicine dispensed or out of stock, and the doctor sees it live.

### 👵 Patient: a plan they can follow and repeat

A care plan with large icons, in the patient's language, read aloud. Dose reminders. The camera checks the strip and warns about a wrong medicine, wrong strength, or the same medicine under another brand. Then the patient explains it back, by voice or typing. If the answer is wrong, the app says the right instruction again.

### 🔔 Caregiver: told when a dose is missed

A dose not confirmed within an hour counts as missed. The caregiver gets an alert, and the doctor sees it too.

<div align="center">
<img src="docs/screens/doctor.png" alt="Doctor: draft, misheard medicine, live status" width="780">
<br><sub><b>Doctor</b> — draft, the "did you say?" choices, and live status from the pharmacy and patient</sub>
<br><br>
<img src="docs/screens/patient.png" alt="Patient: care plan, strip check, teach-back" width="780">
<br><sub><b>Patient</b> — Tamil care plan with reminder, duplicate strip warning, teach-back</sub>
</div>

---

## How it works

```mermaid
flowchart LR
  subgraph phone["Doctor's phone: everything here runs on the phone"]
    mic["Voice or typed notes"]
    asr["Whisper speech to text"]
    rules["Rules read the notes"]
    llm["Gemma fills gaps<br/>only if the words support it"]
    ok["Doctor reviews and approves"]
  end
  srv["Link server (FastAPI)<br/>holds encrypted data only"]
  pharm["Pharmacy and nurse<br/>in a browser"]
  pat["Patient and caregiver app<br/>Care Plan · strip check · teach-back"]

  mic --> asr --> rules --> llm --> ok
  ok -->|"encrypted"| srv
  srv --> pharm
  srv --> pat
  pharm -->|"dispensed / out of stock"| srv
  pat -->|"taken / missed"| srv

  classDef chip fill:#FFF3DC,stroke:#FFA000,color:#3A2A00
  classDef ext fill:#EDEBFF,stroke:#3B2EE8,color:#16125A
  class mic,asr,rules,llm,ok chip
  class srv,pharm,pat ext
```

| Job | Runs on the phone with |
|---|---|
| Speech to text | Whisper (tiny for English; small, tuned for Tamil and Hindi), 8-bit, sherpa-onnx |
| Filling gaps in the draft | Gemma 4 E2B on LiteRT-LM, GPU first, then CPU |
| Reading strips and QR codes | ML Kit with CameraX |
| Reading aloud | The phone's own voices |

Rules check everything the AI produces. A value the AI suggests is kept only if the doctor's words contain it. Patient instructions come from fixed wording, not from the AI.

**Settings > Speed on this phone** shows the time of each AI step, tokens per second, memory use and heat. More in [how it is built](docs/ARCHITECTURE.md) and the [business case](docs/BUSINESS.md).

---

## Security and privacy

- **Audio stays in memory** and is dropped once it becomes text.
- **The phone encrypts a prescription before sharing it.** The key travels in the part of the link that browsers don't send to the server, so the server cannot read it.
- **Links expire**, codes work once, and **every opening is logged**.
- **Nothing is shared without the doctor's approval**, and recording needs the patient's consent.

---

## Status · 15 December 2026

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

---

## Getting started

Needs JDK 21, the Android SDK, Python 3 and Git Bash. Downloads stay inside this folder and out of Git.

```bash
bash scripts/download_assets.sh           # speech engine and models, about 3.4 GB
source scripts/env.sh
cd server && pip install -r requirements.txt && python -m uvicorn app:app --port 8000
cd mobile && ./gradlew :core:test :app:assembleDebug -PcareloopServer=https://your-server
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> **Before the server goes online:** the demo login accepts the code `123456` for every phone number, and anyone can sign up as a verified doctor. Start the server with `CARELOOP_DEMO=0` and a different `CARELOOP_DEMO_OTP`, and never put real patient data on a server running with the defaults.

Models can be downloaded inside the app, or copied with
`adb push .downloads/models/en /sdcard/Android/data/com.careloop.app/files/models/` after opening the app once.

More: [how it is built](docs/ARCHITECTURE.md), [business case](docs/BUSINESS.md).

---

## Roadmap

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

Prototype limits: no SMS (login code is `123456`), doctors are auto-verified unless `CARELOOP_DEMO=0`, and the Android app has the welcome, sign-up, Home, groups and group screens (the consult flow can publish into a group). The app talks to `http://10.0.2.2:8000` by default, which only works on the emulator; on a real phone set a reachable https address in Settings. Code: `server/auth.py`, `groups.py`, `prescriptions.py`, `web/portal/`. Tests: `python -m pytest`.

---

<div align="center">
<sub>Built by <b>Team LimitLess</b> · iQOO Builders Cup 2026 · HealthTech</sub>
</div>
