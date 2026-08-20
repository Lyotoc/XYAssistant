let container: HTMLDivElement | null = null

function getContainer() {
  if (!container) {
    container = document.createElement('div')
    container.className = 'toast-container'
    container.style.cssText = 'position:fixed;top:20px;left:50%;transform:translateX(-50%);z-index:99999;display:flex;flex-direction:column;gap:8px;pointer-events:none;'
    document.body.appendChild(container)
  }
  return container
}

const BG_MAP: Record<string, string> = {
  success: 'rgba(48,209,88,0.92)',
  error: 'rgba(255,69,58,0.92)',
  warning: 'rgba(255,159,10,0.92)',
  info: 'rgba(120,120,128,0.72)',
}

const ICON_MAP: Record<string, string> = {
  success: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><polyline points="20 6 9 17 4 12"/></svg>',
  error: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>',
  warning: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg>',
  info: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><line x1="12" y1="16" x2="12" y2="12"/><line x1="12" y1="8" x2="12.01" y2="8"/></svg>',
}

function show(message: string, type: string = 'info', duration: number = 2500) {
  const el = document.createElement('div')
  el.style.cssText = `
    display:flex;align-items:center;gap:8px;
    padding:10px 18px;border-radius:100px;
    background:${BG_MAP[type] || BG_MAP.info};
    backdrop-filter:blur(20px) saturate(1.8);-webkit-backdrop-filter:blur(20px) saturate(1.8);
    color:#fff;font-size:14px;font-weight:500;
    box-shadow:0 8px 32px rgba(0,0,0,0.18),0 2px 8px rgba(0,0,0,0.08);
    pointer-events:auto;white-space:nowrap;
    animation:toast-in .25s cubic-bezier(.34,1.56,.64,1) forwards;
    font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;
  `
  el.innerHTML = `${ICON_MAP[type] || ''}<span>${message}</span>`
  getContainer().appendChild(el)
  setTimeout(() => {
    el.style.animation = 'toast-out .2s ease forwards'
    setTimeout(() => el.remove(), 200)
  }, duration)
}

let stickyContainer: HTMLDivElement | null = null

function getStickyContainer() {
  if (!stickyContainer) {
    stickyContainer = document.createElement('div')
    stickyContainer.className = 'toast-sticky-container'
    stickyContainer.style.cssText = 'position:fixed;top:20px;right:20px;z-index:99999;display:flex;flex-direction:column;gap:10px;pointer-events:none;max-width:380px;'
    document.body.appendChild(stickyContainer)
  }
  return stickyContainer
}

function sticky(message: string, type: string = 'error') {
  const el = document.createElement('div')
  el.style.cssText = `
    display:flex;align-items:flex-start;gap:10px;
    padding:12px 14px;border-radius:12px;
    background:${BG_MAP[type] || BG_MAP.error};
    backdrop-filter:blur(20px) saturate(1.8);-webkit-backdrop-filter:blur(20px) saturate(1.8);
    color:#fff;font-size:13px;font-weight:500;line-height:1.5;
    box-shadow:0 8px 32px rgba(0,0,0,0.22),0 2px 8px rgba(0,0,0,0.10);
    pointer-events:auto;word-break:break-word;white-space:pre-wrap;
    animation:toast-in .25s cubic-bezier(.34,1.56,.64,1) forwards;
    font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;
  `
  const iconWrap = document.createElement('span')
  iconWrap.style.cssText = 'flex-shrink:0;display:flex;align-items:center;margin-top:1px;'
  iconWrap.innerHTML = ICON_MAP[type] || ICON_MAP.error || ''
  const text = document.createElement('span')
  text.style.cssText = 'flex:1;min-width:0;'
  text.textContent = message
  const closeBtn = document.createElement('button')
  closeBtn.style.cssText = 'flex-shrink:0;border:none;background:transparent;color:rgba(255,255,255,0.85);cursor:pointer;padding:0;margin:-2px -4px 0 0;display:flex;align-items:center;justify-content:center;width:20px;height:20px;border-radius:50%;'
  closeBtn.innerHTML = '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>'
  closeBtn.onmouseenter = () => { closeBtn.style.background = 'rgba(255,255,255,0.18)' }
  closeBtn.onmouseleave = () => { closeBtn.style.background = 'transparent' }
  const dismiss = () => {
    if (!el.isConnected) return
    el.style.animation = 'toast-out .2s ease forwards'
    setTimeout(() => el.remove(), 200)
  }
  closeBtn.onclick = (ev) => {
    ev.stopPropagation()
    dismiss()
  }
  el.appendChild(iconWrap)
  el.appendChild(text)
  el.appendChild(closeBtn)
  el.addEventListener('click', (ev) => {
    if (ev.target === closeBtn || closeBtn.contains(ev.target as Node)) return
  })
  getStickyContainer().appendChild(el)
  return { dismiss }
}

export const toast = {
  success: (msg: string) => show(msg, 'success'),
  error: (msg: string) => show(msg, 'error'),
  warning: (msg: string) => show(msg, 'warning'),
  info: (msg: string) => show(msg, 'info'),
  sticky: (msg: string, type: string = 'error') => sticky(msg, type),
}