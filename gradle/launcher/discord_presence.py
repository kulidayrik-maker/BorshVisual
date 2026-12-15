"""Optional Discord Rich Presence for Borsh Launcher (no Discord token required)."""
import threading
import time

class LauncherPresence:
    def __init__(self, app_id: str = ""):
        self.app_id = str(app_id or "").strip()
        self._mode = "launcher"
        self._running = False
        self._thread = None
        self._rpc = None
        self._lock = threading.RLock()
        self._started = int(time.time())

    def start(self):
        if not self.app_id.isdigit() or not (10 <= len(self.app_id) <= 25):
            return
        if self._running:
            return
        self._running = True
        self._thread = threading.Thread(target=self._loop, name="Borsh-Discord-RPC", daemon=True)
        self._thread.start()

    def set_mode(self, mode: str):
        with self._lock:
            self._mode = mode if mode in ("launcher", "game") else "launcher"
            if self._mode == "game":
                self._close_rpc()

    def _close_rpc(self):
        rpc, self._rpc = self._rpc, None
        if rpc is not None:
            try: rpc.clear()
            except Exception: pass
            try: rpc.close()
            except Exception: pass

    def _loop(self):
        while self._running:
            try:
                with self._lock:
                    mode = self._mode
                    if mode == "game":
                        self._close_rpc()
                    elif self._rpc is None:
                        from pypresence import Presence
                        rpc = Presence(self.app_id)
                        rpc.connect()
                        self._rpc = rpc
                    if self._mode == "launcher" and self._rpc is not None:
                        self._rpc.update(
                            details="BorshVisual Launcher",
                            state="В лаунчере",
                            large_image="borshvisual",
                            large_text="BorshVisual",
                            start=self._started,
                        )
                time.sleep(15 if self._mode == "launcher" else 2)
            except Exception as exc:
                try: log("Discord RPC unavailable", type(exc).__name__, str(exc)[:180])
                except Exception: pass
                with self._lock: self._close_rpc()
                time.sleep(10)

    def stop(self):
        self._running = False
        with self._lock: self._close_rpc()
