import { useState, useEffect, useCallback, useRef } from 'react';
import type { EmitterSubscription } from 'react-native';

import type { DiscoveredPrinter, PrinterStatus, StatusEvent } from './printer';
import {
  connect as connectPrinter,
  disconnect as disconnectPrinter,
  printZpl,
  startDiscovery,
  addPrinterFoundListener,
  addStatusChangedListener,
  addDiscoveryFinishedListener,
  requestBluetoothPermissions,
} from './printer';

interface UseZebraPrinterReturn {
  isConnecting: boolean;
  isConnected: boolean;
  printers: DiscoveredPrinter[];
  status: PrinterStatus | null;
  connect: (macAddress: string) => Promise<void>;
  disconnect: () => Promise<void>;
  startScan: () => Promise<void>;
  print: (zplData: string) => Promise<void>;
  error: string | null;
}

export function useZebraPrinter(): UseZebraPrinterReturn {
  const [isConnecting, setIsConnecting] = useState(false);
  const [isConnected, setIsConnected] = useState(false);
  const [printers, setPrinters] = useState<DiscoveredPrinter[]>([]);
  const [status, setStatus] = useState<PrinterStatus | null>(null);
  const [error, setError] = useState<string | null>(null);

  const subscriptionsRef = useRef<EmitterSubscription[]>([]);

  useEffect(() => {
    const printerSub = addPrinterFoundListener((printer) => {
      setPrinters((prev) => {
        if (prev.some((p) => p.address === printer.address)) {
          return prev;
        }
        return [...prev, printer];
      });
    });

    const finishedSub = addDiscoveryFinishedListener(() => {
      // Scan completado; se puede mostrar indicador visual si se desea
    });

    const statusSub = addStatusChangedListener((event: StatusEvent) => {
      if (event.state === 'CONNECTED') {
        setIsConnected(true);
        setIsConnecting(false);
        setError(null);
      } else if (event.state === 'CONNECTING') {
        setIsConnecting(true);
      } else if (event.state === 'DISCONNECTED') {
        setIsConnected(false);
        setIsConnecting(false);
      } else if (event.state === 'ERROR') {
        setIsConnecting(false);
        setIsConnected(false);
      }
    });

    subscriptionsRef.current = [printerSub, finishedSub, statusSub];

    return () => {
      subscriptionsRef.current.forEach((sub) => sub.remove());
    };
  }, []);

  const connect = useCallback(async (macAddress: string) => {
    setError(null);
    try {
      const hasPermissions = await requestBluetoothPermissions();
      if (!hasPermissions) {
        throw new Error('Permisos de Bluetooth denegados');
      }
      await connectPrinter(macAddress);
    } catch (e: any) {
      setError(e.message || 'Error de conexión');
      throw e;
    }
  }, []);

  const disconnect = useCallback(async () => {
    try {
      await disconnectPrinter();
      setPrinters([]);
      setStatus(null);
    } catch (e: any) {
      setError(e.message || 'Error al desconectar');
    }
  }, []);

  const startScan = useCallback(async () => {
    setPrinters([]);
    setError(null);
    try {
      const hasPermissions = await requestBluetoothPermissions();
      if (!hasPermissions) {
        throw new Error('Permisos de Bluetooth denegados');
      }
      await startDiscovery();
    } catch (e: any) {
      setError(e.message || 'Error al buscar impresoras');
    }
  }, []);

  const print = useCallback(async (zplData: string) => {
    setError(null);
    try {
      await printZpl(zplData);
    } catch (e: any) {
      setError(e.message || 'Error de impresión');
      throw e;
    }
  }, []);

  return {
    isConnecting,
    isConnected,
    printers,
    status,
    connect,
    disconnect,
    startScan,
    print,
    error,
  };
}
