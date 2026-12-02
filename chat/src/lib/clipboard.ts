"use client";

/**
 * Copy text out of the chat, in the order that actually works.
 *
 * Inside MemoSim the chat runs in a JavaFX WebView, where `navigator.clipboard.writeText` has no permission
 * plumbing and fails silently. The desktop bridge exposes `copyText`, which writes the system clipboard from
 * the AWT side. In a browser the async clipboard is the right tool, and `execCommand` covers older engines.
 */

type DesktopBridge = { copyText?: (text: string) => boolean };

export async function copyText(text: string): Promise<boolean> {
  const bridge = (window as unknown as { nlDesktop?: DesktopBridge }).nlDesktop;
  try {
    if (bridge?.copyText && bridge.copyText(text) === true) return true;
  } catch {
    /* fall through to the browser path */
  }

  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    /* WebView / insecure context */
  }

  try {
    const area = document.createElement("textarea");
    area.value = text;
    area.style.position = "fixed";
    area.style.opacity = "0";
    document.body.appendChild(area);
    area.select();
    const ok = document.execCommand("copy");
    area.remove();
    return ok;
  } catch {
    return false;
  }
}
