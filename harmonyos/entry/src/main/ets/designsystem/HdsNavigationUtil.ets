import {
  ScrollEffectType,
  TitleBarStyleOptions,
  HdsNavigationTitleBarOptions,
  HdsNavigationTitleBarStyle,
  TitleBarContentOptions
} from '@kit.UIDesignKit'
import { LengthMetrics } from '@kit.ArkUI'
import { HdsMaterialCompat } from './HdsMaterialCompat'

export class HdsNavigationUtil {
  private static getTitleBarIconColor(useLightIcons: boolean): ResourceColor {
    return useLightIcons ? '#FFFFFFFF' : $r('sys.color.icon_primary')
  }

  private static getTitleBarIconBackgroundColor(useLightIcons: boolean): ResourceColor {
    return useLightIcons ? '#24000000' : $r('sys.color.comp_background_tertiary')
  }

  static buildImmersiveTitleBarStyle(useLightIcons: boolean = false): TitleBarStyleOptions {
    const iconColor = HdsNavigationUtil.getTitleBarIconColor(useLightIcons)
    const iconBackgroundColor = HdsNavigationUtil.getTitleBarIconBackgroundColor(useLightIcons)
    const barStyle: HdsNavigationTitleBarStyle = {
      backgroundStyle: {
        backgroundColor: $r('sys.color.ohos_id_color_background_transparent')
      },
      contentStyle: {
        titleStyle: {
          mainTitleColor: useLightIcons ? '#FFFFFFFF' : $r('sys.color.font_primary')
        },
        menuStyle: {
          backgroundColor: iconBackgroundColor,
          iconColor: iconColor
        },
        backIconStyle: {
          backgroundColor: iconBackgroundColor,
          iconColor: iconColor
        }
      }
    }

    return {
      scrollEffectOpts: {
        enableScrollEffect: true,
        scrollEffectType: ScrollEffectType.IMMERSIVE_GRADIENT_BLUR,
        blurEffectiveStartOffset: LengthMetrics.vp(0),
        blurEffectiveEndOffset: LengthMetrics.vp(56)
      },
      originalStyle: barStyle,
      scrollEffectStyle: barStyle,
      systemMaterialEffect: HdsMaterialCompat.buildImmersiveSystemMaterialEffect()
    }
  }

  static buildImmersiveTitleBarOptions(
    content: TitleBarContentOptions,
    useLightIcons: boolean = false
  ): HdsNavigationTitleBarOptions {
    return {
      style: HdsNavigationUtil.buildImmersiveTitleBarStyle(useLightIcons),
      content: content,
      avoidLayoutSafeArea: true,
      enableComponentSafeArea: false
    }
  }

  static buildNavDestTitleBarOptions(
    content: TitleBarContentOptions,
    useLightIcons: boolean = false
  ): HdsNavigationTitleBarOptions {
    return {
      style: HdsNavigationUtil.buildImmersiveTitleBarStyle(useLightIcons),
      content: content,
      avoidLayoutSafeArea: true,
      enableComponentSafeArea: false
    }
  }
}
