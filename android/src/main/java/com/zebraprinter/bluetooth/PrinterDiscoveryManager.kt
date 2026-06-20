package com.zebraprinter.bluetooth

import android.content.Context
import android.os.Handler
import android.util.Log
import com.zebra.sdk.comm.ConnectionException
import com.zebra.sdk.printer.discovery.BluetoothDiscoverer
import com.zebra.sdk.printer.discovery.DiscoveredPrinter
import com.zebra.sdk.printer.discovery.DiscoveredPrinterBluetooth
import com.zebra.sdk.printer.discovery.DiscoveryHandler

class PrinterDiscoveryManager(
  private val context: Context,
  private val mainHandler: Handler
) : DiscoveryHandler {

  interface DiscoveryCallback {
    fun onPrinterFound(printer: DiscoveredPrinterBluetooth)
    fun onDiscoveryFinished(printers: List<DiscoveredPrinterBluetooth>)
    fun onDiscoveryError(message: String)
  }

  private val discoveredPrinters = mutableListOf<DiscoveredPrinterBluetooth>()

  @Volatile
  var isDiscovering = false
    private set

  private var callback: DiscoveryCallback? = null

  fun startDiscovery(callback: DiscoveryCallback?) {
    this.callback = callback
    discoveredPrinters.clear()
    isDiscovering = true

    Thread {
      try {
        Log.d(TAG, "Starting Bluetooth discovery...")
        BluetoothDiscoverer.findPrinters(context, this@PrinterDiscoveryManager)
      } catch (e: ConnectionException) {
        Log.e(TAG, "Discovery error", e)
        isDiscovering = false
        callback?.let { cb ->
          mainHandler.post { cb.onDiscoveryError(e.message ?: "Discovery error") }
        }
      }
    }.start()
  }

  override fun foundPrinter(printer: DiscoveredPrinter) {
    if (printer is DiscoveredPrinterBluetooth) {
      discoveredPrinters.add(printer)
      Log.d(TAG, "Found printer: ${printer.friendlyName} [${printer.address}]")
      callback?.let { cb ->
        mainHandler.post { cb.onPrinterFound(printer) }
      }
    }
  }

  override fun discoveryFinished() {
    isDiscovering = false
    Log.d(TAG, "Discovery finished. Found ${discoveredPrinters.size} printers")
    callback?.let { cb ->
      mainHandler.post { cb.onDiscoveryFinished(ArrayList(discoveredPrinters)) }
    }
  }

  override fun discoveryError(message: String) {
    isDiscovering = false
    Log.e(TAG, "Discovery error: $message")
    callback?.let { cb ->
      mainHandler.post { cb.onDiscoveryError(message) }
    }
  }

  companion object {
    private const val TAG = "PrinterDiscovery"
  }
}
