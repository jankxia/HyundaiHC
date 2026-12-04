package com.jankxia.hyundaic.connection

import com.jankxia.hyundaic.core.common.identity.HostIdentity
import com.jankxia.hyundaic.core.nearby.NearbySession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** 车机蓝牙地址的来源顺序与格式整理。地址都是合成值。 */
class BluetoothAddressPolicyTest {

    private val property = "0A:1B:2C:3D:4E:5F"
    private val manual = "02:12:34:56:78:9A"

    @Test
    fun wirelessPrefersManualThenSystemProperty() {
        // 手填的优先：系统属性可能读到的是别的设备的地址，二维码带错地址时手机永远连不上、车机还不报错。
        assertEquals(
            BluetoothChoice(manual, BluetoothSource.MANUAL),
            BluetoothAddressPolicy.chooseForWireless(property, manual),
        )
        assertEquals(
            BluetoothChoice(property, BluetoothSource.SYSTEM_PROPERTY),
            BluetoothAddressPolicy.chooseForWireless(property, null),
            "没手填时用系统里读到的",
        )
        assertEquals(
            BluetoothChoice(property, BluetoothSource.SYSTEM_PROPERTY),
            BluetoothAddressPolicy.chooseForWireless(property, "02:00:00:00:00:00"),
            "手填的是占位值时用系统里读到的",
        )
        assertEquals(BluetoothChoice(null, BluetoothSource.UNAVAILABLE), BluetoothAddressPolicy.chooseForWireless(null, ""))
    }

    @Test
    fun propertyKeysCoverCommonVendorsAndHaveNoDuplicates() {
        assertEquals(BluetoothAddressPolicy.SYSTEM_PROPERTY_KEY, BluetoothAddressPolicy.PROPERTY_KEYS.first())
        assertEquals(true, "persist.vehicle.bt.mac_addr" in BluetoothAddressPolicy.PROPERTY_KEYS, "德赛西威一类车机的属性")
        assertEquals(
            BluetoothAddressPolicy.PROPERTY_KEYS.size,
            BluetoothAddressPolicy.PROPERTY_KEYS.distinct().size,
            "不能有重复",
        )
        assertEquals(
            BluetoothAddressPolicy.SETTINGS_KEYS.size,
            BluetoothAddressPolicy.SETTINGS_KEYS.distinct().size,
            "不能有重复",
        )
    }

    @Test
    fun locallyAdministeredBitIsDetected() {
        assertEquals(true, BluetoothAddressPolicy.isLocallyAdministered("02:12:34:56:78:9A"))
        assertEquals(true, BluetoothAddressPolicy.isLocallyAdministered("06:11:22:33:44:55"))
        assertEquals(true, BluetoothAddressPolicy.isLocallyAdministered("0A:1B:2C:3D:4E:5F"), "0x0A 的本地管理位为 1")
        assertEquals(false, BluetoothAddressPolicy.isLocallyAdministered("00:1B:2C:3D:4E:5F"))
        assertEquals(false, BluetoothAddressPolicy.isLocallyAdministered("A8:1B:2C:3D:4E:5F"))
    }

    @Test
    fun manualWins() {
        assertEquals(BluetoothChoice(manual, BluetoothSource.MANUAL), BluetoothAddressPolicy.choose(property, manual))
    }

    @Test
    fun systemPropertyIsUsedWhenManualIsMissingOrUnusable() {
        val expected = BluetoothChoice(property, BluetoothSource.SYSTEM_PROPERTY)
        for (bad in listOf(null, "", "   ", "garbage", "00:00:00:00:00:00", "FF:FF:FF:FF:FF:FF", "02:00:00:00:00:00")) {
            assertEquals(expected, BluetoothAddressPolicy.choose(property, bad), "手填值：$bad")
        }
    }

    @Test
    fun manualIsUsedWhenThePropertyIsMissingOrUnusable() {
        val expected = BluetoothChoice(manual, BluetoothSource.MANUAL)
        for (bad in listOf(null, "", "   ", "garbage", "00:00:00:00:00:00", "FF:FF:FF:FF:FF:FF", "02:00:00:00:00:00")) {
            assertEquals(expected, BluetoothAddressPolicy.choose(bad, manual), "属性值：$bad")
        }
    }

    @Test
    fun unavailableWhenNeitherIsUsable() {
        assertEquals(BluetoothChoice(null, BluetoothSource.UNAVAILABLE), BluetoothAddressPolicy.choose(null, null))
        assertEquals(BluetoothChoice(null, BluetoothSource.UNAVAILABLE), BluetoothAddressPolicy.choose("", "12:34"))
    }

    @Test
    fun normalizesCommonSpellings() {
        assertEquals(property, BluetoothAddressPolicy.normalize("0a:1b:2c:3d:4e:5f"))
        assertEquals(property, BluetoothAddressPolicy.normalize("0A-1B-2C-3D-4E-5F"))
        assertEquals(property, BluetoothAddressPolicy.normalize("0a1b2c3d4e5f"))
        assertEquals(property, BluetoothAddressPolicy.normalize("  0A:1B:2C:3D:4E:5F\n"))
    }

    @Test
    fun rejectsMalformedAndPlaceholderAddresses() {
        for (bad in listOf(
            "0A:1B:2C:3D:4E", "0A:1B:2C:3D:4E:5G", "0A:1B-2C:3D:4E:5F", "0A1B2C3D4E5", "0A:1B:2C:3D:4E:5F:60",
            "00:00:00:00:00:00", "ff:ff:ff:ff:ff:ff", "02:00:00:00:00:00",
        )) {
            assertNull(BluetoothAddressPolicy.normalize(bad), bad)
        }
    }

    @Test
    fun unavailableAddressDerivesTheSameDeviceIdAsThePlaceholder() {
        // 取不到地址时传 null：设备 ID 按退化规则算，与显式写 02:00:00:00:00:00 相同；换了地址就是另一台车。
        val host = HostIdentity("000000", "00", "合成品牌", "合成车机")
        assertEquals(NearbySession.deviceId(host, "02:00:00:00:00:00"), NearbySession.deviceId(host, null))
        assertNotEquals(NearbySession.deviceId(host, null), NearbySession.deviceId(host, property))
    }
}
