package com.myplayer.app.widget

import com.myplayer.app.R

class MyPlayerPillWidgetProvider : BaseMyPlayerWidgetProvider() {
    override val layoutResId: Int = R.layout.widget_myplayer_pill
    override val widgetStyle: WidgetStyle = WidgetStyle.PILL_4X1
}

class MyPlayerSquareWidgetProvider : BaseMyPlayerWidgetProvider() {
    override val layoutResId: Int = R.layout.widget_myplayer_square
    override val widgetStyle: WidgetStyle = WidgetStyle.SQUARE_2X2
}

class MyPlayerWideWidgetProvider : BaseMyPlayerWidgetProvider() {
    override val layoutResId: Int = R.layout.widget_myplayer_wide
    override val widgetStyle: WidgetStyle = WidgetStyle.WIDE_4X2
}
