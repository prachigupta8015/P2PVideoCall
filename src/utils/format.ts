/** "K74Q2X" -> "K74-Q2X" for display. Native code always receives the plain 6 characters. */
export function formatRoomId(roomId: string | null | undefined): string {
  if (!roomId) {
    return "------";
  }
  return roomId.length === 6 ? `${roomId.slice(0, 3)}-${roomId.slice(3)}` : roomId;
}

/** User input / pasted text -> plain uppercase room ID ("k74-q2x" -> "K74Q2X"). */
export function normalizeRoomId(input: string): string {
  return input.replace(/[^a-z0-9]/gi, "").toUpperCase();
}

/** Pulls "ip:port:room" (the QR / Copy details format) out of any pasted text. */
export function parseJoinCode(
  text: string,
): { ip: string; port: string; room: string } | null {
  const m = text.match(
    /(\d{1,3}(?:\.\d{1,3}){3}):(\d{1,5}):([a-z0-9]{3}-?[a-z0-9]{3})/i,
  );
  return m ? { ip: m[1], port: m[2], room: normalizeRoomId(m[3]) } : null;
}

export function initialOf(name: string | null | undefined): string {
  const c = name?.trim().charAt(0);
  return c ? c.toUpperCase() : "?";
}

/** 272000 -> "04:32", 3723000 -> "1:02:03" */
export function formatDuration(ms: number): string {
  const total = Math.max(0, Math.floor(ms / 1000));
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const mm = String(m).padStart(2, "0");
  const ss = String(s).padStart(2, "0");
  return h > 0 ? `${h}:${mm}:${ss}` : `${mm}:${ss}`;
}
