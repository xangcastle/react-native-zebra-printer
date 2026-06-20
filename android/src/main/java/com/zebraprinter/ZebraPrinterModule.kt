package com.zebraprinter

import android.bluetooth.BluetoothAdapter
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.WritableMap
import com.facebook.react.modules.core.DeviceEventManagerModule
import com.zebraprinter.bluetooth.PrinterConnectionManager
import com.zebraprinter.bluetooth.PrinterDiscoveryManager

class ZebraPrinterModule(private val reactContext: ReactApplicationContext) :
  NativeZebraPrinterSpec(reactContext) {

  private val mainHandler = Handler(Looper.getMainLooper())
  private val connectionManager = PrinterConnectionManager(reactContext, mainHandler)
  private val discoveryManager = PrinterDiscoveryManager(reactContext, mainHandler)

  private var listenerCount = 0

  // ------------------------------------------------------------------
  // Estado y eventos
  // ------------------------------------------------------------------

  private fun setState(newState: PrinterConnectionManager.ConnectionState) {
    val params = Arguments.createMap().apply {
      putString("state", newState.name)
    }
    sendEvent(EVENT_STATUS_CHANGED, params)
  }

  private fun sendEvent(eventName: String, params: WritableMap?) {
    mainHandler.post {
      if (reactContext.hasActiveReactInstance()) {
        reactContext
          .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
          .emit(eventName, params)
      }
    }
  }

  private fun ensureBluetoothReady(promise: Promise): Boolean {
    return try {
      val adapter = BluetoothAdapter.getDefaultAdapter()
      if (adapter == null) {
        promise.reject("BLUETOOTH_UNSUPPORTED", "Dispositivo sin adaptador Bluetooth")
        return false
      }
      if (!adapter.isEnabled) {
        promise.reject("BLUETOOTH_DISABLED", "Bluetooth está apagado")
        return false
      }
      true
    } catch (e: SecurityException) {
      promise.reject("PERMISSION_DENIED", "Faltan permisos de Bluetooth", e)
      false
    }
  }

  // ------------------------------------------------------------------
  // Métodos públicos expuestos a JavaScript
  // ------------------------------------------------------------------

  @ReactMethod
  override fun connect(macAddress: String, promise: Promise) {
    if (!ensureBluetoothReady(promise)) return

    setState(PrinterConnectionManager.ConnectionState.CONNECTING)

    connectionManager.connect(macAddress, object : PrinterConnectionManager.ConnectionCallback {
      override fun onConnected(printerInfo: String) {
        setState(PrinterConnectionManager.ConnectionState.CONNECTED)
        val info = Arguments.createMap().apply {
          putString("language", "ZPL")
          putString("macAddress", macAddress)
        }
        promise.resolve(info)
      }

      override fun onDisconnected() {
        // No se usa en el callback de conexión
      }

      override fun onError(error: String) {
        setState(PrinterConnectionManager.ConnectionState.ERROR)
        promise.reject("CONNECTION_FAILED", error)
      }
    })
  }

  @ReactMethod
  override fun disconnect(promise: Promise) {
    connectionManager.disconnect(object : PrinterConnectionManager.ConnectionCallback {
      override fun onConnected(printerInfo: String) {
        // No aplica
      }

      override fun onDisconnected() {
        setState(PrinterConnectionManager.ConnectionState.DISCONNECTED)
        promise.resolve(true)
      }

      override fun onError(error: String) {
        promise.reject("DISCONNECT_ERROR", error)
      }
    })
  }

  @ReactMethod
  override fun isConnected(promise: Promise) {
    promise.resolve(connectionManager.isConnected())
  }

  @ReactMethod
  override fun printZpl(zplData: String, promise: Promise) {
    if (!connectionManager.isConnected()) {
      promise.reject("NOT_CONNECTED", "No hay conexión activa con la impresora")
      return
    }

    connectionManager.printZpl(zplData, object : PrinterConnectionManager.PrintCallback {
      override fun onSuccess() {
        promise.resolve(true)
      }

      override fun onError(error: String) {
        setState(PrinterConnectionManager.ConnectionState.ERROR)
        promise.reject("PRINT_ERROR", error)
      }
    })
  }

  @ReactMethod
  override fun getStatus(promise: Promise) {
    if (!connectionManager.isConnected()) {
      promise.reject("NOT_CONNECTED", "No hay conexión activa")
      return
    }

    connectionManager.getStatus(object : PrinterConnectionManager.StatusCallback {
      override fun onSuccess(status: com.zebra.sdk.printer.PrinterStatus) {
        val result = Arguments.createMap().apply {
          putBoolean("isReady", status.isReadyToPrint)
          putBoolean("isPaused", status.isPaused)
          putBoolean("isHeadOpen", status.isHeadOpen)
          putBoolean("isPaperOut", status.isPaperOut)
        }
        promise.resolve(result)
      }

      override fun onError(error: String) {
        promise.reject("STATUS_ERROR", error)
      }
    })
  }

  @ReactMethod
  override fun startDiscovery(promise: Promise) {
    if (!ensureBluetoothReady(promise)) return

    try {
      discoveryManager.startDiscovery(object : PrinterDiscoveryManager.DiscoveryCallback {
        override fun onPrinterFound(printer: com.zebra.sdk.printer.discovery.DiscoveredPrinterBluetooth) {
          val params = Arguments.createMap().apply {
            putString("address", printer.address)
            putString("name", printer.friendlyName ?: "Unknown Zebra Printer")
            putString("interface", "BLUETOOTH")
          }
          sendEvent(EVENT_PRINTER_FOUND, params)
        }

        override fun onDiscoveryFinished(printers: List<com.zebra.sdk.printer.discovery.DiscoveredPrinterBluetooth>) {
          val params = Arguments.createMap().apply {
            putString("status", "finished")
          }
          sendEvent(EVENT_DISCOVERY_FINISHED, params)
        }

        override fun onDiscoveryError(message: String) {
          val params = Arguments.createMap().apply {
            putString("error", message)
          }
          sendEvent(EVENT_STATUS_CHANGED, params)
        }
      })
      promise.resolve(true)
    } catch (e: Exception) {
      promise.reject("DISCOVERY_ERROR", e.message, e)
    }
  }

  @ReactMethod
  override fun addListener(eventName: String) {
    listenerCount += 1
  }

  @ReactMethod
  override fun removeListeners(count: Double) {
    listenerCount -= count.toInt()
    if (listenerCount < 0) {
      listenerCount = 0
    }
  }

  // ------------------------------------------------------------------
  // Cleanup
  // ------------------------------------------------------------------

  override fun invalidate() {
    super.invalidate()
    connectionManager.close()
  }

  companion object {
    const val NAME = "ZebraPrinter"

    private const val EVENT_PRINTER_FOUND = "ZebraPrinterFound"
    private const val EVENT_DISCOVERY_FINISHED = "ZebraDiscoveryFinished"
    private const val EVENT_STATUS_CHANGED = "ZebraStatusChanged"
  }
}
