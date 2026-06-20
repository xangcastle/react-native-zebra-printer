import { TurboModuleRegistry, type TurboModule } from 'react-native';

export interface PrinterInfo {
  language: string;
  macAddress: string;
}

export interface PrinterStatus {
  isReady: boolean;
  isPaused: boolean;
  isHeadOpen: boolean;
  isPaperOut: boolean;
}

export interface Spec extends TurboModule {
  connect(macAddress: string): Promise<PrinterInfo>;
  disconnect(): Promise<boolean>;
  isConnected(): Promise<boolean>;
  printZpl(zplData: string): Promise<boolean>;
  getStatus(): Promise<PrinterStatus>;
  startDiscovery(): Promise<boolean>;

  // Stubs requeridos por NativeEventEmitter
  addListener(eventName: string): void;
  removeListeners(count: number): void;
}

export default TurboModuleRegistry.getEnforcing<Spec>('ZebraPrinter');
