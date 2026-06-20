import {
  View,
  Text,
  Button,
  FlatList,
  ActivityIndicator,
  StyleSheet,
} from 'react-native';
import { useZebraPrinter } from 'react-native-zebra-printer';

const LABEL_ZPL = `^XA
^FO50,50^A0N,30,30^FDProducto: SKU-8842^FS
^FO50,100^BY3^BCN,80,Y,N,N^FD8842001199^FS
^FO50,200^A0N,20,20^FDCantidad: 24 unidades^FS
^XZ`;

export default function App() {
  const {
    isConnecting,
    isConnected,
    printers,
    connect,
    disconnect,
    startScan,
    print,
    error,
  } = useZebraPrinter();

  return (
    <View style={styles.container}>
      <Text style={styles.title}>Impresora Zebra</Text>

      {error && <Text style={styles.error}>{error}</Text>}

      {isConnected ? (
        <>
          <Text style={styles.connected}>Conectado</Text>
          <Button title="Imprimir etiqueta" onPress={() => print(LABEL_ZPL)} />
          <View style={styles.spacer} />
          <Button title="Desconectar" onPress={disconnect} />
        </>
      ) : (
        <>
          <Button
            title={isConnecting ? 'Conectando...' : 'Buscar impresoras'}
            onPress={startScan}
            disabled={isConnecting}
          />
          {isConnecting && <ActivityIndicator style={styles.loader} />}
        </>
      )}

      <FlatList
        data={printers}
        keyExtractor={(item) => item.address}
        renderItem={({ item }) => (
          <View style={styles.printerRow}>
            <Text style={styles.printerName}>{item.name}</Text>
            <Text>{item.address}</Text>
            {!isConnected && (
              <Button title="Conectar" onPress={() => connect(item.address)} />
            )}
          </View>
        )}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    padding: 20,
    paddingTop: 60,
  },
  title: {
    fontSize: 18,
    fontWeight: 'bold',
    marginBottom: 10,
  },
  error: {
    color: 'red',
    marginVertical: 10,
  },
  connected: {
    color: 'green',
    marginVertical: 10,
  },
  loader: {
    marginTop: 10,
  },
  spacer: {
    height: 10,
  },
  printerRow: {
    padding: 10,
    borderBottomWidth: 1,
    borderBottomColor: '#ccc',
  },
  printerName: {
    fontWeight: 'bold',
  },
});
