package com.zebraprinter.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Handler
import android.util.Log
import com.zebra.sdk.comm.BluetoothConnection
import com.zebra.sdk.comm.BluetoothConnectionInsecure
import com.zebra.sdk.comm.Connection
import com.zebra.sdk.printer.PrinterLanguage
import com.zebra.sdk.printer.PrinterStatus
import com.zebra.sdk.printer.ZebraPrinter
import com.zebra.sdk.printer.ZebraPrinterFactory
import java.nio.charset.StandardCharsets

class PrinterConnectionManager(
  private val context: Context,
  private val mainHandler: Handler
) {

  enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
  }

  interface ConnectionCallback {
    fun onConnected(printerInfo: String)
    fun onDisconnected()
    fun onError(error: String)
  }

  interface PrintCallback {
    fun onSuccess()
    fun onError(error: String)
  }

  interface StatusCallback {
    fun onSuccess(status: PrinterStatus)
    fun onError(error: String)
  }

  private var connection: Connection? = null
  private var printer: ZebraPrinter? = null
  private var macAddress: String? = null

  @Volatile
  var state = ConnectionState.DISCONNECTED
    private set

  fun getMacAddress(): String? = macAddress

  fun isConnected(): Boolean = connection?.isConnected ?: false

  fun connect(macAddress: String, callback: ConnectionCallback?) {
    this.macAddress = macAddress
    state = ConnectionState.CONNECTING

    Thread {
      try {
        if (connection?.isConnected == true) {
          connection?.close()
        }

        ensureBluetoothReady(macAddress)

        var conn: Connection? = null
        var lastError: Exception? = null

        try {
          Log.d(TAG, "Trying secure BluetoothConnection...")
          conn = BluetoothConnection(macAddress)
          conn.open()
          Log.d(TAG, "Secure connection succeeded")
        } catch (e: Exception) {
          lastError = e
          Log.w(TAG, "Secure connection failed: ${e.message}")

          try {
            conn?.close()
          } catch (_: Exception) {
            // ignore
          }

          try {
            Log.d(TAG, "Trying insecure BluetoothConnection...")
            conn = BluetoothConnectionInsecure(macAddress)
            conn.open()
            Log.d(TAG, "Insecure connection succeeded")
            lastError = null
          } catch (e2: Exception) {
            Log.e(TAG, "Insecure connection also failed: ${e2.message}")
            lastError = e2
          }
        }

        if (lastError != null) {
          throw lastError
        }

        connection = conn

        // Forzar modo ZPL inmediatamente después de conectar
        try {
          Log.d(TAG, "Setting printer to ZPL mode...")
          val setZplCmd = "! U1 setvar \"device.languages\" \"zpl\"\r\n"
          connection?.write(setZplCmd.toByteArray(StandardCharsets.UTF_8))
          Thread.sleep(800)
          Log.d(TAG, "ZPL mode set successfully")
        } catch (e: Exception) {
          Log.w(TAG, "Could not set ZPL mode: ${e.message}")
        }

        val info = try {
          printer = ZebraPrinterFactory.getInstance(PrinterLanguage.ZPL, connection)
          "${connection?.getSimpleConnectionName()} | ZPL Mode"
        } catch (e: Exception) {
          Log.w(TAG, "Could not create ZebraPrinter instance: ${e.message}")
          "Connected (ZPL)"
        }

        state = ConnectionState.CONNECTED
        callback?.let { cb ->
          mainHandler.post { cb.onConnected(info) }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Connection failed", e)
        state = ConnectionState.ERROR
        callback?.let { cb ->
          mainHandler.post { cb.onError(getFriendlyError(e)) }
        }
      }
    }.start()
  }

  private fun ensureBluetoothReady(macAddress: String) {
    try {
      val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
      val adapter = btManager.adapter ?: return

      if (!adapter.isEnabled) {
        Log.w(TAG, "Bluetooth is not enabled")
        return
      }

      val device = adapter.getRemoteDevice(macAddress) ?: return
      Log.d(TAG, "Device bond state: ${device.bondState}")

      if (device.bondState == BluetoothDevice.BOND_NONE) {
        Log.d(TAG, "Device not bonded, attempting to create bond...")
        device.createBond()
        Thread.sleep(3000)
      }
    } catch (e: Exception) {
      Log.w(TAG, "Could not prepare Bluetooth: ${e.message}")
    }
  }

  private fun getFriendlyError(e: Exception): String {
    val msg = e.message ?: e.javaClass.simpleName
    return when {
      msg.contains("read failed", ignoreCase = true) ||
        msg.contains("socket might closed", ignoreCase = true) ->
        "Could not connect to printer.\n\n" +
          "Possible causes:\n" +
          "- Printer is not powered on\n" +
          "- Printer is out of range\n" +
          "- Another device is already connected\n" +
          "- Printer needs to be paired first\n\n" +
          "Try: Settings > Bluetooth > Pair with the printer first."

      msg.contains("Permission", ignoreCase = true) ->
        "Bluetooth permission denied. Please grant Bluetooth permissions in Settings."

      else -> msg
    }
  }

  fun disconnect(callback: ConnectionCallback?) {
    Thread {
      try {
        connection?.close()
        connection = null
        printer = null
        state = ConnectionState.DISCONNECTED
        macAddress = null
        Log.d(TAG, "Disconnected")
        callback?.let { cb ->
          mainHandler.post { cb.onDisconnected() }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Disconnect error", e)
        callback?.let { cb ->
          mainHandler.post { cb.onError(e.message ?: "Disconnect error") }
        }
      }
    }.start()
  }

  fun printZpl(zplData: String, callback: PrintCallback?) {
    if (!isConnected()) {
      callback?.let { cb ->
        mainHandler.post { cb.onError("Not connected to printer") }
      }
      return
    }

    Thread {
      try {
        connection?.write(zplData.toByteArray(StandardCharsets.UTF_8))
        Thread.sleep(500)
        Log.d(TAG, "Print successful")
        callback?.let { cb ->
          mainHandler.post { cb.onSuccess() }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Print failed", e)
        callback?.let { cb ->
          mainHandler.post { cb.onError(e.message ?: "Print failed") }
        }
      }
    }.start()
  }

  fun sendCommand(command: String, callback: PrintCallback?) {
    if (!isConnected()) {
      callback?.let { cb ->
        mainHandler.post { cb.onError("Not connected to printer") }
      }
      return
    }

    Thread {
      try {
        if (printer != null) {
          printer?.sendCommand(command)
        } else {
          connection?.write(command.toByteArray(StandardCharsets.UTF_8))
        }
        Thread.sleep(200)
        callback?.let { cb ->
          mainHandler.post { cb.onSuccess() }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Command failed", e)
        callback?.let { cb ->
          mainHandler.post { cb.onError(e.message ?: "Command failed") }
        }
      }
    }.start()
  }

  fun getStatus(callback: StatusCallback?) {
    if (!isConnected()) {
      callback?.let { cb ->
        mainHandler.post { cb.onError("Not connected to printer") }
      }
      return
    }

    Thread {
      try {
        val activePrinter = printer ?: ZebraPrinterFactory.getInstance(PrinterLanguage.ZPL, connection)
        val status = activePrinter.getCurrentStatus()
        callback?.let { cb ->
          mainHandler.post { cb.onSuccess(status) }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Status error", e)
        callback?.let { cb ->
          mainHandler.post { cb.onError(e.message ?: "Status error") }
        }
      }
    }.start()
  }

  fun close() {
    try {
      connection?.close()
    } catch (_: Exception) {
      // ignore
    }
  }

  companion object {
    private const val TAG = "PrinterConnection"
  }
}
