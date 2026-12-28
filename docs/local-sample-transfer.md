# Local sample transfer

## Transfer from a Mac or PC

1. Connect the tablet and computer to the same Wi-Fi network. A guest Wi-Fi network that blocks devices from reaching each other will not work.
2. On the tablet, open **Sampler → TRANSFER → START TRANSFER** and keep BeatFlux in the foreground.
3. Scan the QR code shown on the tablet with a phone camera or QR reader to open the temporary upload link without typing. If the scanning device is not the Mac/PC, share or hand off the opened link to that computer.
4. The **COPY LINK (TABLET)** button copies the address to the tablet clipboard only. The full address remains visible as a fallback.
5. Open the link in Safari, Chrome or another browser on the computer. Choose files or drag them from Finder/Explorer onto the page. The page shows each upload result.
6. On the tablet, open **Sampler → EDIT → select a pad → LOAD AUDIO** and choose the uploaded file. Android 10 and newer show uploads under **Music/BeatFlux**. If the Android picker labels an audio file generically, the latest app lets you select it and then validates it as audio.

The page accepts WAV, MP3, M4A, AAC, OGG and FLAC up to 8 MiB per file, with a 16-file limit per session. The sampler still decodes only files it can play and currently limits each pad to 10 seconds. When loading audio, the Android picker accepts generic document MIME types too; the decoder rejects non-audio content with an error.

## How this works

This is a browser upload over the local Wi-Fi network. Finder or Explorer does not mount a shared disk. The app starts a listener only after you tap **START TRANSFER**, displays a random 128-bit bearer token in the URL, binds to the tablet's active Wi-Fi IPv4 address and makes no outgoing network requests. There is no cloud service or discovery protocol.

The session ends after 15 minutes, after 16 successful files, when you press **STOP SERVER**, or when BeatFlux leaves the foreground. Anyone who can access the full temporary link while the session is open can upload files, so do not share the link. Start a new session if Wi-Fi changes or the address expires.

Android 10 and newer place files in the public Music/BeatFlux folder. Android 8 and 9 use the app-specific Music folder to avoid broad storage access; that folder may be harder to browse with the system file picker. Target SDK 35 currently uses the INTERNET permission for this listener. Android's current guidance requires an ACCESS_LOCAL_NETWORK permission flow when the app targets SDK 37, so that must be implemented before raising targetSdk to 37.

## Troubleshooting

- If BeatFlux says no Wi-Fi is available, connect the tablet to Wi-Fi and start a new session.
- If the computer cannot open the link, check that both devices are on the same network and that guest/client isolation is off.
- If upload is rejected, check the 8 MiB limit and supported extension.
- If the link no longer works, restart it from Sampler. The temporary session does not persist in the background.
