// The offline Android host injects this narrow interface before the bundle starts.
declare global {
  interface Window {
    PalmstayDevice?: {
      beginBackup(): void
      appendBackup(part: string): boolean
      saveBackup(): void
      copyQuote(text: string): void
      printQuote(): void
    }
  }
}

export const device = window.PalmstayDevice

export function printQuote() {
  if (device) device.printQuote()
  else window.print()
}

export function saveBackup(json: string, filename: string) {
  if (device) {
    device.beginBackup()
    for (let i = 0; i < json.length; i += 32768) {
      if (!device.appendBackup(json.slice(i, i + 32768))) throw new Error('Could not export this backup.')
    }
    device.saveBackup()
    return
  }
  const url = URL.createObjectURL(new Blob([json], { type: 'application/json' }))
  const link = document.createElement('a')
  link.download = filename
  link.href = url
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 30000)
}
