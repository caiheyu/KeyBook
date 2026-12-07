// Clipboard write with delayed clearing for sensitive values, mirroring the
// Android SensitiveClipboard: a sensitive copy is overwritten with "" after
// 60 seconds. The countdown is absolute; the wipe only executes while the page
// can write the clipboard, so it retries on window focus, tab visibility and
// any user interaction in the page. Copying again replaces the pending value;
// a copy made elsewhere in this page cancels it.
const CLEAR_DELAY_MS = 60_000

let pendingValue: string | null = null
let expiresAt = 0
let timerId: number | null = null
// Bumped on every copy; a delayed clear must not wipe or forget a newer copy.
let generation = 0
// Clipboard writes are serialized so a delayed clear can never interleave
// with (or land after) a fresh copy from a click that woke it up.
let writeQueue: Promise<unknown> = Promise.resolve()

function enqueue<T>(write: () => Promise<T>): Promise<T> {
  const run = writeQueue.then(write, write)
  writeQueue = run.catch(() => undefined)
  return run
}

function cancelTimer() {
  if (timerId !== null) {
    window.clearTimeout(timerId)
    timerId = null
  }
}

function forgetPending() {
  pendingValue = null
  expiresAt = 0
  cancelTimer()
}

async function attemptClear() {
  timerId = null
  if (pendingValue === null) return
  const clearGeneration = generation
  try {
    await enqueue(() => navigator.clipboard.writeText(''))
    if (clearGeneration === generation) forgetPending()
  } catch {
    // Not focused or clipboard busy: retried on the next focus or interaction.
  }
}

function scheduleClear() {
  cancelTimer()
  if (pendingValue === null) return
  const remaining = expiresAt - Date.now()
  if (remaining <= 0) {
    void attemptClear()
  } else {
    timerId = window.setTimeout(() => void attemptClear(), remaining)
  }
}

export async function copyToClipboard(value: string, sensitive: boolean): Promise<boolean> {
  generation++
  const copyGeneration = generation
  try {
    await enqueue(() => navigator.clipboard.writeText(value))
  } catch {
    // The clipboard is unchanged, so any earlier sensitive copy keeps its
    // pending clear (mirrors the Android restore-on-failed-write rule).
    return false
  }
  if (copyGeneration !== generation) return true
  if (sensitive) {
    pendingValue = value
    expiresAt = Date.now() + CLEAR_DELAY_MS
    scheduleClear()
  } else {
    forgetPending()
  }
  return true
}

// The clipboard now holds content the user copied in this page; it is no
// longer ours to wipe. writeText above does not fire these events.
for (const type of ['copy', 'cut'] as const) {
  document.addEventListener(type, () => forgetPending())
}
document.addEventListener('visibilitychange', () => {
  if (document.hidden) cancelTimer()
  else scheduleClear()
})
window.addEventListener('blur', cancelTimer)
window.addEventListener('focus', scheduleClear)
// The document can regain write access without a window focus event (an
// embedded view, or a clipboard that was busy at expiry time); any user
// activity in the page is a safe moment to retry.
document.addEventListener('pointerdown', scheduleClear)
document.addEventListener('keydown', scheduleClear)
