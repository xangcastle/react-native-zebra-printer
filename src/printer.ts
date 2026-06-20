import { NativeEventEmitter, Platform, PermissionsAndroid } from 'react-native';
import type { EmitterSubscription } from 'react-native';

import NativeZebraPrinter from './NativeZebraPrinter';

export interface DiscoveredPrinter {
  address: string;
  name: string;
  interface: string;
}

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

export interface StatusEvent {
  state: 'DISCONNECTED' | 'CONNECTING' | 'CONNECTED' | 'ERROR';
}

export interface DiscoveryResult {
  status: string;
}

const eventEmitter = new NativeEventEmitter(NativeZebraPrinter);

export function connect(macAddress: string): Promise<PrinterInfo> {
  return NativeZebraPrinter.connect(macAddress);
}

export function disconnect(): Promise<boolean> {
  return NativeZebraPrinter.disconnect();
}

export function isConnected(): Promise<boolean> {
  return NativeZebraPrinter.isConnected();
}

export function getStatus(): Promise<PrinterStatus> {
  return NativeZebraPrinter.getStatus();
}

export function printZpl(zplData: string): Promise<boolean> {
  return NativeZebraPrinter.printZpl(zplData);
}

export function startDiscovery(): Promise<boolean> {
  return NativeZebraPrinter.startDiscovery();
}

export function addPrinterFoundListener(
  callback: (printer: DiscoveredPrinter) => void
): EmitterSubscription {
  return eventEmitter.addListener(
    'ZebraPrinterFound',
    callback as (arg: object) => void
  );
}

export function addDiscoveryFinishedListener(
  callback: (result: DiscoveryResult) => void
): EmitterSubscription {
  return eventEmitter.addListener(
    'ZebraDiscoveryFinished',
    callback as (arg: object) => void
  );
}

export function addStatusChangedListener(
  callback: (event: StatusEvent) => void
): EmitterSubscription {
  return eventEmitter.addListener(
    'ZebraStatusChanged',
    callback as (arg: object) => void
  );
}

export async function requestBluetoothPermissions(): Promise<boolean> {
  if (Platform.OS !== 'android') {
    return true;
  }

  if (Platform.Version >= 31) {
    const results = await PermissionsAndroid.requestMultiple([
      PermissionsAndroid.PERMISSIONS.BLUETOOTH_SCAN!,
      PermissionsAndroid.PERMISSIONS.BLUETOOTH_CONNECT!,
    ]);
    return (
      results[PermissionsAndroid.PERMISSIONS.BLUETOOTH_SCAN!] ===
        PermissionsAndroid.RESULTS.GRANTED &&
      results[PermissionsAndroid.PERMISSIONS.BLUETOOTH_CONNECT!] ===
        PermissionsAndroid.RESULTS.GRANTED
    );
  }

  const result = await PermissionsAndroid.request(
    PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION!
  );
  return result === PermissionsAndroid.RESULTS.GRANTED;
}
