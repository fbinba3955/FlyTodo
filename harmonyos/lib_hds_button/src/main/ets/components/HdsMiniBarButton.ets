import deviceInfo from '@ohos.deviceInfo';
import { HdsTabs, SystemMaterialParams } from '@kit.UIDesignKit';

class HdsSystemMaterialParamsCompat {
  materialType: number;
  materialLevel: number;

  constructor(materialType: number, materialLevel: number) {
    this.materialType = materialType;
    this.materialLevel = materialLevel;
  }
}

export class HdsButtonMaterialType {
  static readonly NONE: number = 0;
  static readonly ADAPTIVE: number = 100;
  static readonly IMMERSIVE: number = 101;
}

export class HdsButtonMaterialLevel {
  static readonly EXQUISITE: number = 0;
  static readonly GENTLE: number = 1;
  static readonly SMOOTH: number = 2;
  static readonly ADAPTIVE: number = 10;
}

/**
 * HdsMiniBarButton 浮动迷你栏按钮组件
 * 基于 HdsTabs 的沉浸光感浮动按钮，支持全方位自定义配置
 */
@ComponentV2
export struct HdsMiniBarButton {
  // ==================== 尺寸参数 ====================

  /**
   * 按钮栏宽度
   * @default 50
   */
  @Param barWidth: number = 50;

  /**
   * 按钮栏高度
   * @default 50
   */
  @Param barHeight: number = 50;

  /**
   * 容器内边距（防止光效被裁切）
   * @default 8
   */
  @Param contentPadding: number = 8;

  /**
   * 容器尺寸，优先使用此值，未设置时自动计算
   * @default undefined
   */
  @Param containerSize: SizeOptions | undefined = undefined;

  // ==================== 图标参数 ====================

  /**
   * 图标资源（SymbolGlyph 资源类型）
   * @default $r('sys.symbol.plus')
   */
  @Param iconResource: Resource = $r('sys.symbol.plus');

  /**
   * 图标大小
   * @default 27
   */
  @Param iconSize: number = 27;

  /**
   * 图标颜色数组（支持渐变效果）
   * @default [Color.Gray]
   */
  @Param iconColor: ResourceColor[] = [Color.Gray];

  // ==================== 浮动样式参数 ====================

  /**
   * 遮罩颜色
   * @default Color.Transparent
   */
  @Param maskColor: ResourceColor = Color.Transparent;

  /**
   * 按钮栏底部边距
   * @default 8
   */
  @Param barBottomMargin: number = 0;

  /**
   * 材质类型（沉浸式效果）
   * @default HdsButtonMaterialType.IMMERSIVE
   */
  @Param materialType: number = HdsButtonMaterialType.IMMERSIVE;

  /**
   * 材质级别
   * @default HdsButtonMaterialLevel.ADAPTIVE
   */
  @Param materialLevel: number = HdsButtonMaterialLevel.ADAPTIVE;

  /**
   * API21/22 降级胶囊背景色
   * @default '#66FFFFFF'
   */
  @Param fallbackBackgroundColor: ResourceColor = '#66FFFFFF';

  /**
   * API21/22 降级胶囊描边色
   * @default '#80FFFFFF'
   */
  @Param fallbackBorderColor: ResourceColor = '#80FFFFFF';

  /**
   * API21/22 降级胶囊阴影色
   * @default '#00000000'
   */
  @Param fallbackShadowColor: ResourceColor = '#00000000';

  /**
   * API21/22 降级胶囊描边线宽
   * @default 1
   */
  @Param fallbackStrokeWidth: number = 1;

  /**
   * API21/22 降级胶囊圆角；小于等于 0 时使用 barHeight / 2
   * @default 0
   */
  @Param fallbackCornerRadius: number = 0;

  /**
   * API21/22 降级胶囊阴影半径
   * @default 0
   */
  @Param fallbackShadowRadius: number = 0;

  /**
   * API21/22 降级胶囊阴影 Y 偏移
   * @default 0
   */
  @Param fallbackShadowOffsetY: number = 0;

  // ==================== 布局参数 ====================

  /**
   * 按钮栏位置
   * @default BarPosition.End
   */
  @Param barPosition: BarPosition = BarPosition.End;

  /**
   * 按钮栏是否与内容重叠
   * @default true
   */
  @Param barOverlap: boolean = true;

  // ==================== 事件回调 ====================

  /**
   * 按钮点击事件回调
   * @default undefined
   */
  @Param onButtonClick: (() => void) | undefined = undefined;

  // ==================== 构建函数 ====================

  /**
   * 默认按钮图标构建函数
   * 使用 SymbolGlyph 渲染默认图标
   */
  @Builder
  defaultButtonBuilder() {
    SymbolGlyph(this.iconResource)
      .fontSize(this.iconSize)
      .fontColor(this.iconColor)
  }

  /**
   * 自定义内容槽位
   * 默认使用图标构建函数，可通过尾随闭包自定义内容
   */
  @BuilderParam buttonContent: () => void = this.defaultButtonBuilder;

  // ==================== 私有方法 ====================

  /**
   * 计算容器尺寸
   * 如果已设置 containerSize 则直接使用，否则根据 barWidth、barHeight 和 padding 计算
   * @returns 容器尺寸配置
   */
  private getComputedContainerSize(): SizeOptions {
    if (this.containerSize !== undefined) {
      return this.containerSize;
    }
    return {
      width: this.barWidth,
      height: this.barHeight
    };
  }

  private isFloatingStyleSupported(): boolean {
    return deviceInfo.sdkApiVersion >= 23;
  }

  private buildSystemMaterialEffect(): SystemMaterialParams | undefined {
    if (!this.isFloatingStyleSupported()) {
      return undefined;
    }
    return new HdsSystemMaterialParamsCompat(this.materialType, this.materialLevel) as SystemMaterialParams;
  }

  private handleButtonClick(): void {
    if (this.onButtonClick) {
      this.onButtonClick();
    }
  }

  private getFallbackCornerRadius(): number {
    if (this.fallbackCornerRadius > 0) {
      return this.fallbackCornerRadius;
    }
    return this.barHeight / 2;
  }

  @Builder
  private FloatingHdsTabsButton() {
    HdsTabs() {
      TabContent()
        .tabBar(this.buttonContent())
    }
    .width(this.barWidth)
    .height(this.barHeight)
    .barWidth(this.barWidth)
    .barHeight(this.barHeight)
    .barOverlap(this.barOverlap)
    .barPosition(this.barPosition)
    .backgroundColor(Color.Transparent)
    .barFloatingStyle({
      barWidth: {
        smallWidth: this.barWidth,
        mediumWidth: this.barWidth,
        largeWidth: this.barWidth
      },
      barSideMargin: 0,
      gradientMask: {
        maskColor: this.maskColor,
        maskHeight: 0
      },
      barBottomMargin: this.barBottomMargin,
      systemMaterialEffect: this.buildSystemMaterialEffect()
    })
    .borderRadius(this.getFallbackCornerRadius())
    .clip(true)
    .onTabBarClick(() => {
      this.handleButtonClick();
    })
  }

  @Builder
  private FallbackCapsuleButton() {
    Stack({ alignContent: Alignment.Center }) {
      this.buttonContent()
    }
    .width(this.barWidth)
    .height(this.barHeight)
    .borderRadius(this.getFallbackCornerRadius())
    .backgroundBlurStyle(BlurStyle.Regular)
    .backgroundColor(this.fallbackBackgroundColor)
    .border({ width: this.fallbackStrokeWidth, color: this.fallbackBorderColor })
    .shadow({
      radius: this.fallbackShadowRadius,
      color: this.fallbackShadowColor,
      offsetX: 0,
      offsetY: this.fallbackShadowOffsetY
    })
    .clip(true)
    .onClick(() => {
      this.handleButtonClick();
    })
  }

  // ==================== UI 构建 ====================

  /**
   * 构建组件 UI
   * 使用 Row 包裹 HdsTabs 实现浮动按钮效果
   */
  build() {
    Row() {
      if (this.isFloatingStyleSupported()) {
        this.FloatingHdsTabsButton()
      } else {
        this.FallbackCapsuleButton()
      }
    }
    .size(this.getComputedContainerSize())
    .borderRadius(this.getFallbackCornerRadius())
    .shadow({
      radius: this.fallbackShadowRadius > 0 ? this.fallbackShadowRadius : 10,
      color: this.fallbackShadowColor !== '#00000000' ? this.fallbackShadowColor : 'rgba(0, 0, 0, 0.08)',
      offsetX: 0,
      offsetY: this.fallbackShadowOffsetY > 0 ? this.fallbackShadowOffsetY : 3
    })
    .justifyContent(FlexAlign.Center)
    .alignItems(VerticalAlign.Center)
  }
}
