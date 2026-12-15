import { uiMaterial } from '@kit.ArkUI'
import deviceInfo from '@ohos.deviceInfo'
import { Logger } from '../utils/Logger'

const TAG: string = 'HomeTitleMaterialCompat'

/**
 * Provides native API 26+ ImmersiveMaterial for HdsNavigation root title glass pills.
 * Falls back to undefined on older API levels or unsupported devices so callers render
 * a BlurStyle.Regular glass pill instead.
 */
export class HomeTitleMaterialCompat {
  private static checked: boolean = false
  private static material: uiMaterial.Material | undefined = undefined

  static getMaterial(): uiMaterial.Material | undefined {
    if (HomeTitleMaterialCompat.checked) {
      return HomeTitleMaterialCompat.material
    }

    HomeTitleMaterialCompat.checked = true
    if (deviceInfo.sdkApiVersion < 26) {
      Logger.info(TAG, `title backdrop=fallback_glass reason=api_below_26 api=${deviceInfo.sdkApiVersion}`)
      return undefined
    }

    try {
      if (!uiMaterial.isImmersiveMaterialSupported()) {
        Logger.info(TAG, `title backdrop=fallback_glass reason=unsupported api=${deviceInfo.sdkApiVersion}`)
        return undefined
      }

      HomeTitleMaterialCompat.material = new uiMaterial.ImmersiveMaterial({
        style: uiMaterial.ImmersiveStyle.REGULAR,
        interactive: true,
        lightEffect: {}
      })
      Logger.info(TAG, `title backdrop=immersive_material api=${deviceInfo.sdkApiVersion}`)
      return HomeTitleMaterialCompat.material
    } catch (error) {
      Logger.error(TAG, `title backdrop=fallback_glass reason=error api=${deviceInfo.sdkApiVersion} err=${JSON.stringify(error)}`)
      return undefined
    }
  }
}
