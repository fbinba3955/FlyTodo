import { vibrator } from '@kit.SensorServiceKit'

export class HapticUtil {
  static soft(): void {
    HapticUtil.trigger('haptic.effect.soft')
  }

  static click(): void {
    HapticUtil.trigger('haptic.effect.click')
  }

  static hard(): void {
    HapticUtil.trigger('haptic.effect.hard')
  }

  static sharp(): void {
    HapticUtil.trigger('haptic.effect.sharp')
  }

  private static trigger(effectId: string): void {
    try {
      vibrator.startVibration(
        { type: 'preset', effectId: effectId, count: 1 },
        { usage: 'touch' }
      ).catch((): void => {
      })
    } catch (_) {
    }
  }
}
