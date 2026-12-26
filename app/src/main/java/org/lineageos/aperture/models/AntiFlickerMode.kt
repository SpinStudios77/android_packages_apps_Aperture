/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.aperture.models

/**
 * What to do against the flickering of electric light, which shows as bands in pictures and videos.
 * The exposure time has to fit the frequency of the power grid.
 */
enum class AntiFlickerMode {
    /**
     * The camera finds out by itself.
     */
    AUTO,

    /**
     * 50 Hz, like in most of the world.
     */
    HZ_50,

    /**
     * 60 Hz, like in North America.
     */
    HZ_60,
}
