export interface NormalizedUrlPlan {
  primaryUrl: string
  fallbackUrl: string
  isExplicitProtocol: boolean
  isPrivateHost: boolean
  hostDisplay: string
}

export class ServerUrlNormalizer {
  /**
   * Normalizes user-entered server addresses:
   * - trims whitespace
   * - strips trailing slashes and accidental /api/v1 suffix
   * - detects private LAN IPs / localhost / .local / .lan / custom non-443 ports -> prefer http://, fallback https://
   * - detects public domains without protocol -> prefer https://, fallback http:// (requires explicit user confirmation)
   */
  static buildPlan(rawInput: string): NormalizedUrlPlan {
    let cleaned = rawInput.trim()
    while (cleaned.endsWith('/')) {
      cleaned = cleaned.substring(0, cleaned.length - 1)
    }
    const lower = cleaned.toLowerCase()
    if (lower.endsWith('/api/v1')) {
      cleaned = cleaned.substring(0, cleaned.length - 7)
    } else if (lower.endsWith('/api')) {
      cleaned = cleaned.substring(0, cleaned.length - 4)
    }
    while (cleaned.endsWith('/')) {
      cleaned = cleaned.substring(0, cleaned.length - 1)
    }

    if (cleaned.length === 0) {
      return {
        primaryUrl: '',
        fallbackUrl: '',
        isExplicitProtocol: false,
        isPrivateHost: false,
        hostDisplay: ''
      }
    }

    const hasHttp = cleaned.toLowerCase().startsWith('http://')
    const hasHttps = cleaned.toLowerCase().startsWith('https://')
    const isExplicitProtocol = hasHttp || hasHttps

    let withoutScheme = cleaned
    if (hasHttp) {
      withoutScheme = cleaned.substring(7)
    } else if (hasHttps) {
      withoutScheme = cleaned.substring(8)
    }

    const slashIndex = withoutScheme.indexOf('/')
    const hostPort = slashIndex >= 0 ? withoutScheme.substring(0, slashIndex) : withoutScheme
    const hostDisplay = hostPort
    const isPrivate = ServerUrlNormalizer.isPrivateOrCustomPort(hostPort)

    if (isExplicitProtocol) {
      const protocolPrefix = hasHttp ? 'http://' : 'https://'
      return {
        primaryUrl: `${protocolPrefix}${withoutScheme}`,
        fallbackUrl: '',
        isExplicitProtocol: true,
        isPrivateHost: isPrivate,
        hostDisplay: hostDisplay
      }
    }

    if (isPrivate) {
      return {
        primaryUrl: `http://${withoutScheme}`,
        fallbackUrl: `https://${withoutScheme}`,
        isExplicitProtocol: false,
        isPrivateHost: true,
        hostDisplay: hostDisplay
      }
    }

    return {
      primaryUrl: `https://${withoutScheme}`,
      fallbackUrl: `http://${withoutScheme}`,
      isExplicitProtocol: false,
      isPrivateHost: false,
      hostDisplay: hostDisplay
    }
  }

  static normalizeSingle(rawInput: string): string {
    return ServerUrlNormalizer.buildPlan(rawInput).primaryUrl
  }

  static resolveFullUrl(baseUrl: string, pathOrUrl: string): string {
    if (!pathOrUrl) {
      return ''
    }
    const trimmed = pathOrUrl.trim()
    if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
      return trimmed
    }
    const base = baseUrl.endsWith('/') ? baseUrl.substring(0, baseUrl.length - 1) : baseUrl
    const rel = trimmed.startsWith('/') ? trimmed : `/${trimmed}`
    return `${base}${rel}`
  }

  static isPrivateOrCustomPort(hostPort: string): boolean {
    let host = hostPort.trim().toLowerCase()
    let portStr = ''
    if (host.startsWith('[')) {
      const endBracket = host.indexOf(']')
      if (endBracket > 0) {
        const after = host.substring(endBracket + 1)
        host = host.substring(1, endBracket)
        if (after.startsWith(':')) {
          portStr = after.substring(1)
        }
      }
    } else {
      const colonIdx = host.lastIndexOf(':')
      if (colonIdx > 0) {
        portStr = host.substring(colonIdx + 1)
        host = host.substring(0, colonIdx)
      }
    }

    if (portStr.length > 0 && portStr !== '443') {
      return true
    }
    if (host === 'localhost' || host === '127.0.0.1' || host === '::1') {
      return true
    }
    if (host.endsWith('.local') || host.endsWith('.lan') || host.endsWith('.internal') || host.endsWith('.home')) {
      return true
    }
    if (host.startsWith('10.') || host.startsWith('192.168.')) {
      return true
    }
    if (host.startsWith('172.')) {
      const parts = host.split('.')
      if (parts.length >= 2) {
        const second = Number(parts[1])
        if (second >= 16 && second <= 31) {
          return true
        }
      }
    }
    return false
  }
}
