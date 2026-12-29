// The offline Android host injects this narrow interface before the bundle starts.
declare global {
  interface Window {
    PalmstayResult?: (request: number, result: number) => void
    PalmstayDevice?: {
      readHotel(previous: boolean, id: number): void
      readPart(offset: number): string
      saveHotel(id: number): void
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
    stage(json)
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

function stage(json: string) {
  if (!device) throw new Error('Device storage unavailable.')
  device.beginBackup()
  for (let i = 0; i < json.length;) {
    let end = Math.min(json.length, i + 32768)
    if (end < json.length && /[\uD800-\uDBFF]/.test(json[end - 1])) end--
    if (!device.appendBackup(json.slice(i, end))) throw new Error('Could not transfer backup.')
    i = end
  }
}

let sequence = 0
const callbacks = new Map<number, (result: number) => void>()
if (device) window.PalmstayResult = (id, result) => callbacks.get(id)?.(result)
function request(run: (id: number) => void) {
  const id = ++sequence
  return new Promise<number>((resolve, reject) => {
    const timer = setTimeout(() => {
      callbacks.delete(id)
      reject(new Error('Storage timed out. Reopen Palmstay before retrying.'))
    }, 60000)
    callbacks.set(id, (result) => {
      clearTimeout(timer)
      callbacks.delete(id)
      resolve(result)
    })
    try {
      run(id)
    } catch (e) {
      callbacks.delete(id)
      clearTimeout(timer)
      reject(e)
    }
  })
}

export const phoneStore = {
  async read(previous: boolean) {
    const size = await request((id) => device!.readHotel(previous, id))
    if (size === -1) return null
    if (size < 0)
      throw new Error(
        previous ? 'No readable previous save.' : 'Could not read local data or recovery copies.',
      )
    let data = ''
    while (data.length < size) {
      const part = device!.readPart(data.length)
      if (!part) throw new Error('Incomplete device data.')
      data += part
    }
    return data
  },
  async write(json: string) {
    stage(json)
    if ((await request((id) => device!.saveHotel(id))) !== 0)
      throw new Error('Save failed. Check free space and try again.')
  },
}
