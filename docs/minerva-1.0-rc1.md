# Minerva 1.0 RC1 — physical validation

This is a release candidate, not a certified headset OS. Requires a compatible Android handset, passive phone VR headset and Shizuku for native app windows. Only Praia and Cinema virtual scenes. Camera passthrough is optional.

Validation on S24 FE (do not report as passed until physically tested):
1. Open desktop without headset. Start Shizuku, grant Minerva access, launch Chrome and a second installed app. Verify focus, minimize, restore and close.
2. Install phone into headset seated, choose Lentes, adjust IPD / screen-to-lens distance / distortion for the actual headset, recenter. The grid is a reference, not an eye measurement. Stop if dizzy or double vision persists.
3. Test gaze / physical button and optional hand tracking separately. Drag and resize, lose hand tracking, verify no unintended click.
4. Save Trabajo/Pessoal workspace, exit and reopen, explicitly restore. Layout only, not app contents.
5. Switch Praia/Cinema and camera (with permission). Revoke permission outside the app, then reopen; verify virtual fallback. Never use camera passthrough as a navigation or safety aid.
6. Enable FPS in start screen; record displayed frame intervals in Auto and Economy during short seated tests. No FPS/battery guarantee. Existing thermal stop safeguards remain. Do not deliberately overheat.
7. Report handset software version, headset model, selected render profile, FPS, perceived blur, app launch failures. No screen recordings or private app contents needed.

Changes: live workspace metric label, optional FPS indicator, status update throttled to 500 ms, actual window count invalidates status, optical reference panel, camera fallback and stale room texture release, restore cinema placement before gather. No wearable branch changes. No external API required for VR.
