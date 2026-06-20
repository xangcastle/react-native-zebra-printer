export {
  connect,
  disconnect,
  isConnected,
  getStatus,
  printZpl,
  startDiscovery,
  addPrinterFoundListener,
  addDiscoveryFinishedListener,
  addStatusChangedListener,
  requestBluetoothPermissions,
} from './printer';

export type {
  DiscoveredPrinter,
  PrinterInfo,
  PrinterStatus,
  StatusEvent,
  DiscoveryResult,
} from './printer';

export { useZebraPrinter } from './useZebraPrinter';
