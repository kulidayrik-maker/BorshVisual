"""Best-effort Windows SMTC monitor for the currently playing desktop media session.

This only reads title/artist/album, playback position and optional cover art. It does
not capture audio, download media or control the source application.
"""
from __future__ import annotations

import asyncio
import json
import logging
import threading
from io import BytesIO
import time
from pathlib import Path


class MediaSessionMonitor:
    def __init__(self, config_dir: Path):
        self.config_dir = Path(config_dir)
        self.status_file = self.config_dir / "borshvisual-media.json"
        self.cover_file = self.config_dir / "borshvisual-media-cover.png"
        self._stop = threading.Event()
        self._thread: threading.Thread | None = None

    def start(self) -> None:
        if self._thread and self._thread.is_alive():
            return
        self.config_dir.mkdir(parents=True, exist_ok=True)
        self._stop.clear()
        self._thread = threading.Thread(target=self._thread_main, name="BorshMediaSession", daemon=True)
        self._thread.start()

    def stop(self) -> None:
        self._stop.set()
        if self._thread and self._thread.is_alive():
            self._thread.join(timeout=1.5)

    def _thread_main(self) -> None:
        try:
            asyncio.run(self._poll())
        except Exception as exc:  # Optional OS media integration must never stop Minecraft.
            logging.getLogger("borsh.media").info("Windows media-session monitor unavailable: %s", exc)

    async def _poll(self) -> None:
        try:
            from winrt.windows.media.control import GlobalSystemMediaTransportControlsSessionManager
        except Exception as exc:
            self._write({"title": "", "artist": "", "source": "", "playing": False,
                         "position_seconds": 0, "duration_seconds": 0, "reason": "Windows media API unavailable"})
            logging.getLogger("borsh.media").info("PyWinRT media module not installed: %s", exc)
            return

        manager = await GlobalSystemMediaTransportControlsSessionManager.request_async()
        last_cover_key = ""
        while not self._stop.is_set():
            try:
                session = manager.get_current_session()
                if session is None:
                    self._write({"title": "", "artist": "", "source": "", "playing": False,
                                 "position_seconds": 0, "duration_seconds": 0})
                else:
                    props = await session.try_get_media_properties_async()
                    playback = session.get_playback_info()
                    timeline = session.get_timeline_properties()
                    state = str(getattr(playback, "playback_status", "")).lower()
                    is_playing = "playing" in state
                    position = self._seconds(getattr(timeline, "position", None))
                    start = self._seconds(getattr(timeline, "start_time", None))
                    end = self._seconds(getattr(timeline, "end_time", None))
                    duration = max(0.0, end - start) if end > start else 0.0
                    title = str(getattr(props, "title", "") or "").strip()
                    artist = str(getattr(props, "artist", "") or "").strip()
                    album = str(getattr(props, "album_title", "") or "").strip()
                    source = str(getattr(session, "source_app_user_model_id", "") or "").strip()
                    data = {"title": title, "artist": artist, "album": album, "source": source,
                            "playing": bool(is_playing and title), "position_seconds": position,
                            "duration_seconds": duration, "updated_at": time.time()}
                    self._write(data)
                    key = f"{title}|{artist}|{album}"
                    if key != last_cover_key:
                        last_cover_key = key
                        await self._save_thumbnail(getattr(props, "thumbnail", None))
            except Exception as exc:
                logging.getLogger("borsh.media").debug("SMTC poll failed: %s", exc)
            # A half-second cadence keeps lyric timing reasonably smooth without busy polling.
            await asyncio.sleep(.5)

    @staticmethod
    def _seconds(value) -> float:
        if value is None:
            return 0.0
        try:
            return max(0.0, float(value.total_seconds()))
        except Exception:
            try:
                return max(0.0, float(value) / 10_000_000.0)
            except Exception:
                return 0.0

    async def _save_thumbnail(self, reference) -> None:
        if reference is None:
            try:
                self.cover_file.unlink(missing_ok=True)
            except OSError:
                pass
            return
        try:
            from winrt.windows.storage.streams import DataReader
            stream = await reference.open_read_async()
            size = int(stream.size)
            if size <= 0 or size > 5 * 1024 * 1024:
                return
            reader = DataReader(stream.get_input_stream_at(0))
            await reader.load_async(size)
            buf = bytearray(size)
            reader.read_bytes(buf)
            reader.close()
            # SMTC may return JPEG or PNG; Minecraft's NativeImage loader expects PNG.
            from PIL import Image
            converted = BytesIO()
            with Image.open(BytesIO(buf)) as image:
                image.convert("RGBA").save(converted, format="PNG", optimize=True)
            tmp = self.cover_file.with_suffix(".png.tmp")
            tmp.write_bytes(converted.getvalue())
            tmp.replace(self.cover_file)
        except Exception as exc:
            logging.getLogger("borsh.media").debug("SMTC thumbnail unavailable: %s", exc)

    def _write(self, data: dict) -> None:
        try:
            tmp = self.status_file.with_suffix(".json.tmp")
            tmp.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
            tmp.replace(self.status_file)
        except OSError as exc:
            logging.getLogger("borsh.media").warning("Cannot write media status: %s", exc)
