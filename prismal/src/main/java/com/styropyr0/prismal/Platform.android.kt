package com.styropyr0.prismal

import android.os.Build

internal val platformPipeline: PrismalGlassPipeline
    get() = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> PrismalGlassPipeline.Liquid
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> PrismalGlassPipeline.Standard
        else -> PrismalGlassPipeline.Legacy
    }

internal fun isPlatformSupported(): Boolean = Build.VERSION.SDK_INT >= PrismalGlass.MIN_SDK

internal fun canClipToPathOutline(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

internal fun needsGlassLayerRefresh(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
