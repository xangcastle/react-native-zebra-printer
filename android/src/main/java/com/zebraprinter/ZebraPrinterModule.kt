package com.zebraprinter

import com.facebook.react.bridge.ReactApplicationContext

class ZebraPrinterModule(reactContext: ReactApplicationContext) :
  NativeZebraPrinterSpec(reactContext) {

  override fun multiply(a: Double, b: Double): Double {
    return a * b
  }

  companion object {
    const val NAME = NativeZebraPrinterSpec.NAME
  }
}
