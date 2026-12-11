package com.myplayer.app.widget

import com.myplayer.app.R

class MyPlayerPillWidgetProvider : BaseMyPlayerWidgetProvider() {
    override val layoutResId: Int = R.layout.widget_myplayer_pill
    override val artworkSizeDp: Int = 44
    override val artworkRadiusDp: Float = 22f
    override val supportsBadge: Boolean = false
}

class MyPlayerSquareWidgetProvider : BaseMyPlayerWidgetProvider() {
    override val layoutResId: Int = R.layout.widget_myplayer_square
    override val artworkSizeDp: Int = 52
    override val artworkRadiusDp: Float = 14f
}

class MyPlayerWideWidgetProvider : BaseMyPlayerWidgetProvider() {
    override val layoutResId: Int = R.layout.widget_myplayer_wide
    override val artworkSizeDp: Int = 92
    override val artworkRadiusDp: Float = 16f
}
