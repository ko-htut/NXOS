# NX sound pack (C4)

These are original NX sounds, synthesized in `make_sounds.py`. It uses no samples, only pure Python plus ffmpeg/libopus.
The timbres are kalimba, a soft bell and a bubble pop. All melodies use C major pentatonic.

| Group | Sounds | Default |
|---|---|---|
| ringtones | NX_Hello, NX_Bubbles | NX_Hello (`ro.config.ringtone`) |
| notifications | NX_Pop, NX_Chime, NX_Leaf | NX_Pop (`ro.config.notification_sound`) |
| alarms | NX_Morning | NX_Morning (`ro.config.alarm_alert`, appended) |
| ui | Lock, Unlock, ChargingStarted, WirelessChargingStarted, LowBattery | These replace the stock files of the same name |

`python3 make_sounds.py` writes `out/<group>/*.ogg` (Opus, 48 kHz, mono) and `out/wav/` previews.
`work/nx-system/build_nx_system.py` copies them to `/system/product/media/audio/`.

The `ro.config.*` defaults only apply when the sound settings are first created, for example after a factory reset.
On the existing phone they were set by hand with `settings put system ringtone|notification_sound|alarm_alert`
to the internal media URIs.
