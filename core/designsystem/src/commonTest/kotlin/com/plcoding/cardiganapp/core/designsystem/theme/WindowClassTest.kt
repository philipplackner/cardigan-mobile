package com.plcoding.cardiganapp.core.designsystem.theme

import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

/*
 * Break vectors:
 * - width just below / at each breakpoint (600, 840), including fractional dp
 * - height just below / at 480, for widths that would otherwise be tablet or desktop
 * - height rule overriding a very wide window (landscape phone)
 * - zero size (window not measured yet)
 * - tall but narrow window (height must not promote a phone)
 */
class WindowClassTest {
    private val tallHeight = 1000.dp

    @Test
    fun zero_size_is_phone() {
        assertThat(windowClassOf(0.dp, 0.dp)).isEqualTo(WindowClass.Phone)
    }

    @Test
    fun width_just_below_600_is_phone() {
        assertThat(windowClassOf(599.9.dp, tallHeight)).isEqualTo(WindowClass.Phone)
    }

    @Test
    fun width_exactly_600_is_tablet() {
        assertThat(windowClassOf(600.dp, tallHeight)).isEqualTo(WindowClass.Tablet)
    }

    @Test
    fun width_just_below_840_is_tablet() {
        assertThat(windowClassOf(839.9.dp, tallHeight)).isEqualTo(WindowClass.Tablet)
    }

    @Test
    fun width_exactly_840_is_desktop() {
        assertThat(windowClassOf(840.dp, tallHeight)).isEqualTo(WindowClass.Desktop)
    }

    @Test
    fun tablet_portrait_834_wide_is_tablet() {
        assertThat(windowClassOf(834.dp, 1194.dp)).isEqualTo(WindowClass.Tablet)
    }

    @Test
    fun tablet_landscape_1194_wide_is_desktop() {
        assertThat(windowClassOf(1194.dp, 834.dp)).isEqualTo(WindowClass.Desktop)
    }

    @Test
    fun split_screen_500_wide_on_a_tablet_is_phone() {
        assertThat(windowClassOf(500.dp, 834.dp)).isEqualTo(WindowClass.Phone)
    }

    @Test
    fun tall_narrow_window_stays_phone() {
        assertThat(windowClassOf(390.dp, 2000.dp)).isEqualTo(WindowClass.Phone)
    }

    @Test
    fun landscape_phone_844_by_390_is_phone() {
        assertThat(windowClassOf(844.dp, 390.dp)).isEqualTo(WindowClass.Phone)
    }

    @Test
    fun height_just_below_480_overrides_a_tablet_width() {
        assertThat(windowClassOf(700.dp, 479.9.dp)).isEqualTo(WindowClass.Phone)
    }

    @Test
    fun height_just_below_480_overrides_a_desktop_width() {
        assertThat(windowClassOf(2000.dp, 479.9.dp)).isEqualTo(WindowClass.Phone)
    }

    @Test
    fun height_exactly_480_with_desktop_width_is_desktop() {
        assertThat(windowClassOf(900.dp, 480.dp)).isEqualTo(WindowClass.Desktop)
    }

    @Test
    fun height_exactly_480_with_tablet_width_is_tablet() {
        assertThat(windowClassOf(700.dp, 480.dp)).isEqualTo(WindowClass.Tablet)
    }
}
