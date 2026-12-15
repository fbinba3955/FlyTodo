import deviceInfo from '@ohos.deviceInfo'
import { SystemMaterialParams } from '@kit.UIDesignKit'

class HdsSystemMaterialParamsCompat {
  materialType: number
  materialLevel: number

  constructor(materialType: number, materialLevel: number) {
    this.materialType = materialType
    this.materialLevel = materialLevel
  }
}

export class HdsMaterialCompat {
  private static readonly MATERIAL_TYPE_IMMERSIVE: number = 101
  private static readonly MATERIAL_LEVEL_EXQUISITE: number = 0
  private static readonly MATERIAL_LEVEL_ADAPTIVE: number = 10

  static buildImmersiveSystemMaterialEffect(): SystemMaterialParams | undefined {
    if (deviceInfo.sdkApiVersion < 23) {
      return undefined
    }
    return new HdsSystemMaterialParamsCompat(
      HdsMaterialCompat.MATERIAL_TYPE_IMMERSIVE,
      HdsMaterialCompat.MATERIAL_LEVEL_EXQUISITE
    ) as SystemMaterialParams
  }

  static buildAdaptiveImmersiveMaterialEffect(): SystemMaterialParams | undefined {
    if (deviceInfo.sdkApiVersion < 23) {
      return undefined
    }
    return new HdsSystemMaterialParamsCompat(
      HdsMaterialCompat.MATERIAL_TYPE_IMMERSIVE,
      HdsMaterialCompat.MATERIAL_LEVEL_ADAPTIVE
    ) as SystemMaterialParams
  }

  static isFloatingStyleSupported(): boolean {
    return deviceInfo.sdkApiVersion >= 23
  }
}
