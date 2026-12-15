# Architecture proposal

Status: **proposed, not yet confirmed**. Nothing here has been built or measured yet.

## Demo loop (proposed first milestone)

1. Doctor dictates or types a consultation in Tamil, English or Hindi.
2. The phone structures it into a prescription. The doctor edits it and taps Approve.
3. The doctor shares a link and a one-time code with the pharmacy, which marks each item dispensed, out of stock or substitute suggested.
4. The patient's phone shows the Care Plan with large icons, reads it aloud and sets dose alarms.
5. The patient scans a medicine strip and sees match, mismatch or duplicate.
6. The app asks the patient to explain their medicines and corrects mistakes by voice.

Second milestone: nurse view, caregiver plan and missed-dose alert, recording a live consultation.

## Parts

| Part | Proposal | Notes |
|---|---|---|
| `mobile/` | Kotlin + Jetpack Compose, one app with doctor, patient and caregiver roles | Same stack as iQForge |
| Speech to text | sherpa-onnx with per-language Tamil and Hindi models | Mixed speech is the biggest unknown. Test first. Typing is always available |
| Language model | Small model (candidate: Gemma 4 E2B, about 2.6 GB) behind a `PlanEngine` interface | LiteRT-LM first; iQForge's llama.cpp + Hexagon path is the fallback. Tamil quality is unverified |
| Strip OCR | ML Kit Latin recognizer + CameraX | Targets printed English drug names. Handwriting is out of scope |
| Read-aloud | Android TextToSpeech, Tamil / Hindi / English | Voice availability must be checked on the demo phone |
| Reminders | AlarmManager + notifications | Missed dose = not confirmed within a set window |
| Storage | Room, app-private, backup disabled | |
| `server/` | FastAPI + SQLite, also serves the pharmacy and nurse pages | Needs hosting so other devices can open links |

## Safety rules

- The model only drafts. Nothing is shared until the doctor approves it.
- Every drug, dose and duration must trace to the doctor's words. Anything missing is left blank and flagged, never guessed.
- Patient medicine instructions come from reviewed Tamil / Hindi / English templates filled with approved fields, not free model text.
- Strip matching and teach-back scoring are rule-based comparisons with the approved prescription. Low OCR confidence says "can't tell, ask your pharmacist".
- Red flags come from what the doctor approved.
- Recording requires a consent screen. Audio is deleted after transcription.
- Demo uses fictional patients only. This is a prototype, not a certified medical device.

## Sharing and privacy

Audio, transcripts and AI processing stay on the phone. Browser links mean the approved prescription itself must leave it, so:

- The phone encrypts the prescription. The key travels in the link's `#fragment`, which browsers do not send to the server.
- The server holds ciphertext, per-item status, expiry, role and an access log.
- The link opens only with a one-time code, limited attempts and an expiry. The doctor passes the code separately; paid SMS is out of scope.
- Dispensed / given events refer to item ids, not drug names.

Accurate claim: "AI runs on the phone; shared prescriptions are end-to-end encrypted", not "data never leaves the phone".

## Build order

1. Schema, validation rules and templates, with unit tests
2. App shell, doctor typed input, approval, Care Plan
3. Server and pharmacy view
4. Speech and language model on the target phone
5. Strip scan, reminders, teach-back
6. Second milestone
