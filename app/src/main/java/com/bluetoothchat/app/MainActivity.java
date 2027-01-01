package com.bluetoothchat.app;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final int REQUEST_PERMISSIONS = 100;
    private static final int REQUEST_ENABLE_BT = 101;
    private static final int REQUEST_DISCOVERABLE = 102;
    private static final UUID APP_UUID =
            UUID.fromString("7c2e3a10-8b4f-4d9a-a6c1-4f7e2b9d1055");
    private static final String SERVICE_NAME = "BluetoothChatService";

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothServerSocket serverSocket;
    private AcceptThread acceptThread;
    private ConnectThread connectThread;
    private ConnectedThread connectedThread;

    private TextView statusText;
    private TextView emptyChatText;
    private LinearLayout messagesLayout;
    private ScrollView chatScroll;
    private EditText messageInput;
    private Button sendButton;
    private ListView devicesList;
    private ArrayAdapter<String> devicesAdapter;

    private final ArrayList<BluetoothDevice> devices = new ArrayList<>();
    private boolean receiverRegistered = false;
    private boolean serverStarted = false;
    private boolean activityDestroyed = false;

    private final BroadcastReceiver discoveryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null) addDevice(device);
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                showToast("Scan finished");
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildInterface();

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        if (bluetoothAdapter == null) {
            statusText.setText("This phone does not support Bluetooth.");
            setControlsEnabled(false);
            return;
        }

        registerBluetoothReceiver();
        if (hasRequiredPermissions()) {
            prepareBluetooth();
        } else {
            requestRequiredPermissions();
        }
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundColor(Color.rgb(246, 248, 251));

        TextView title = new TextView(this);
        title.setText("Bluetooth chat");
        title.setTextSize(25);
        title.setTextColor(Color.rgb(24, 40, 65));
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(42)));

        statusText = new TextView(this);
        statusText.setText("Checking Bluetooth...");
        statusText.setTextSize(13);
        statusText.setTextColor(Color.rgb(70, 85, 105));
        root.addView(statusText, new LinearLayout.LayoutParams(-1, dp(30)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button scanButton = makeButton("Scan devices");
        Button discoverButton = makeButton("Make discoverable");
        actions.addView(scanButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, dp(44), 1);
        second.leftMargin = dp(8);
        actions.addView(discoverButton, second);
        root.addView(actions);

        scanButton.setOnClickListener(v -> startDiscovery());
        discoverButton.setOnClickListener(v -> makeDiscoverable());

        TextView devicesTitle = sectionTitle("NEARBY / PAIRED DEVICES");
        root.addView(devicesTitle);

        devicesList = new ListView(this);
        devicesAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        devicesList.setAdapter(devicesAdapter);
        root.addView(devicesList, new LinearLayout.LayoutParams(-1, dp(145)));
        devicesList.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < devices.size()) connectTo(devices.get(position));
        });

        TextView chatTitle = sectionTitle("MESSAGES");
        root.addView(chatTitle);

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        chatScroll.setBackgroundColor(Color.WHITE);
        messagesLayout = new LinearLayout(this);
        messagesLayout.setOrientation(LinearLayout.VERTICAL);
        messagesLayout.setPadding(dp(10), dp(10), dp(10), dp(10));
        chatScroll.addView(messagesLayout);
        LinearLayout.LayoutParams chatParams = new LinearLayout.LayoutParams(-1, 0, 1);
        chatParams.topMargin = dp(4);
        root.addView(chatScroll, chatParams);

        emptyChatText = new TextView(this);
        emptyChatText.setText("Connect to another phone to start chatting.");
        emptyChatText.setTextColor(Color.GRAY);
        emptyChatText.setTextSize(13);
        emptyChatText.setGravity(Gravity.CENTER);
        messagesLayout.addView(emptyChatText);

        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(0, dp(8), 0, 0);

        messageInput = new EditText(this);
        messageInput.setSingleLine(true);
        messageInput.setHint("Write a message...");
        messageInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        messageInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        composer.addView(messageInput, new LinearLayout.LayoutParams(0, dp(50), 1));

        sendButton = makeButton("Send");
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(dp(82), dp(50));
        sendParams.leftMargin = dp(8);
        composer.addView(sendButton, sendParams);
        root.addView(composer);

        sendButton.setOnClickListener(v -> sendMessage());
        messageInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });

        setContentView(root);
        setControlsEnabled(false);
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        return button;
    }

    private TextView sectionTitle(String value) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(11);
        text.setTypeface(null, android.graphics.Typeface.BOLD);
        text.setTextColor(Color.rgb(90, 105, 125));
        text.setPadding(0, dp(12), 0, dp(5));
        return text;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setControlsEnabled(boolean enabled) {
        if (devicesList != null) devicesList.setEnabled(enabled);
        if (messageInput != null) messageInput.setEnabled(enabled);
        if (sendButton != null) sendButton.setEnabled(enabled);
    }

    private boolean hasRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
        }
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            requestPermissions(new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE
            }, REQUEST_PERMISSIONS);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQUEST_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS) {
            if (hasRequiredPermissions()) prepareBluetooth();
            else {
                statusText.setText("Bluetooth permissions are required to use this app.");
                showToast("Please allow the requested Bluetooth permissions.");
            }
        }
    }

    private void registerBluetoothReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(discoveryReceiver, filter);
        }
        receiverRegistered = true;
    }

    private void prepareBluetooth() {
        if (bluetoothAdapter == null || activityDestroyed) return;
        try {
            if (!bluetoothAdapter.isEnabled()) {
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQUEST_ENABLE_BT);
                return;
            }
            setControlsEnabled(true);
            loadPairedDevices();
            statusText.setText("Bluetooth is on • Waiting for a connection");
            startServer();
        } catch (SecurityException e) {
            statusText.setText("Bluetooth permission was denied.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ENABLE_BT) {
            if (resultCode == RESULT_OK) prepareBluetooth();
            else statusText.setText("Turn on Bluetooth to use chat.");
        } else if (requestCode == REQUEST_DISCOVERABLE) {
            if (resultCode > 0) showToast("Your phone is discoverable temporarily.");
            else showToast("Discoverability was not enabled.");
        }
    }

    private void loadPairedDevices() {
        try {
            Set<BluetoothDevice> paired = bluetoothAdapter.getBondedDevices();
            for (BluetoothDevice device : paired) addDevice(device);
        } catch (SecurityException e) {
            showToast("Bluetooth permission is missing.");
        }
    }

    private void addDevice(BluetoothDevice device) {
        try {
            String name = device.getName();
            if (name == null || name.trim().isEmpty()) name = "Unknown device";
            String address = device.getAddress();
            for (BluetoothDevice existing : devices) {
                if (existing.getAddress().equals(address)) return;
            }
            devices.add(device);
            devicesAdapter.add(name + "\n" + address);
            devicesAdapter.notifyDataSetChanged();
        } catch (SecurityException e) {
            showToast("Bluetooth permission is missing.");
        }
    }

    private void startDiscovery() {
        if (!hasRequiredPermissions()) {
            requestRequiredPermissions();
            return;
        }
        try {
            if (!bluetoothAdapter.isEnabled()) {
                prepareBluetooth();
                return;
            }
            if (bluetoothAdapter.isDiscovering()) bluetoothAdapter.cancelDiscovery();
            statusText.setText("Scanning for nearby devices...");
            boolean started = bluetoothAdapter.startDiscovery();
            if (!started) showToast("Could not start scanning. Try again.");
        } catch (SecurityException e) {
            showToast("Allow Bluetooth permissions first.");
        }
    }

    private void makeDiscoverable() {
        if (!hasRequiredPermissions()) {
            requestRequiredPermissions();
            return;
        }
        try {
            Intent intent = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            intent.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
            startActivityForResult(intent, REQUEST_DISCOVERABLE);
        } catch (SecurityException e) {
            showToast("Allow Bluetooth permissions first.");
        }
    }

    private synchronized void startServer() {
        if (serverStarted || activityDestroyed || connectedThread != null) return;
        serverStarted = true;
        acceptThread = new AcceptThread();
        acceptThread.start();
    }

    private void connectTo(BluetoothDevice device) {
        if (device == null) return;
        if (!hasRequiredPermissions()) {
            requestRequiredPermissions();
            return;
        }
        try {
            if (bluetoothAdapter.isDiscovering()) bluetoothAdapter.cancelDiscovery();
            if (connectThread != null) connectThread.cancel();
            if (connectedThread != null) connectedThread.cancel();
            statusText.setText("Connecting to " + safeName(device) + "...");
            connectThread = new ConnectThread(device);
            connectThread.start();
        } catch (SecurityException e) {
            showToast("Bluetooth permission is missing.");
        }
    }

    private String safeName(BluetoothDevice device) {
        try {
            String name = device.getName();
            return name == null ? device.getAddress() : name;
        } catch (SecurityException e) {
            return "device";
        }
    }

    private synchronized void onConnected(BluetoothSocket socket, BluetoothDevice device) {
        if (activityDestroyed) {
            closeQuietly(socket);
            return;
        }
        if (connectedThread != null) connectedThread.cancel();
        connectedThread = new ConnectedThread(socket);
        connectedThread.start();
        runOnUiThread(() -> {
            statusText.setText("Connected to " + safeName(device));
            addSystemMessage("Connected to " + safeName(device));
            setControlsEnabled(true);
        });
    }

    private void onConnectionFailed(String reason) {
        runOnUiThread(() -> {
            statusText.setText("Connection failed: " + reason);
            showToast("Connection failed: " + reason);
        });
        synchronized (this) {
            serverStarted = false;
            startServer();
        }
    }

    private void onDisconnected() {
        synchronized (this) {
            connectedThread = null;
            serverStarted = false;
            if (!activityDestroyed) startServer();
        }
        runOnUiThread(() -> {
            statusText.setText("Disconnected • Waiting for a connection");
            addSystemMessage("Connection closed.");
        });
    }

    private void sendMessage() {
        String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) return;
        ConnectedThread connection;
        synchronized (this) {
            connection = connectedThread;
        }
        if (connection == null) {
            showToast("Connect to another phone first.");
            return;
        }
        if (connection.write(message)) {
            addChatMessage(message, true);
            messageInput.setText("");
        } else {
            showToast("Message could not be sent.");
        }
    }

    private void addChatMessage(String message, boolean sent) {
        runOnUiThread(() -> {
            if (emptyChatText != null) emptyChatText.setVisibility(View.GONE);
            TextView bubble = new TextView(this);
            bubble.setText(message);
            bubble.setTextSize(15);
            bubble.setTextColor(sent ? Color.WHITE : Color.rgb(30, 42, 58));
            bubble.setPadding(dp(12), dp(9), dp(12), dp(9));
            bubble.setBackgroundColor(sent ? Color.rgb(35, 112, 210) : Color.rgb(230, 235, 242));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    Math.min(getResources().getDisplayMetrics().widthPixels - dp(90), dp(280)),
                    -2);
            params.gravity = sent ? Gravity.RIGHT : Gravity.LEFT;
            params.topMargin = dp(5);
            params.bottomMargin = dp(5);
            messagesLayout.addView(bubble, params);
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void addSystemMessage(String message) {
        runOnUiThread(() -> {
            if (emptyChatText != null) emptyChatText.setVisibility(View.GONE);
            TextView note = new TextView(this);
            note.setText(message);
            note.setTextSize(11);
            note.setTextColor(Color.GRAY);
            note.setGravity(Gravity.CENTER);
            note.setPadding(0, dp(5), 0, dp(5));
            messagesLayout.addView(note);
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void showToast(String message) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
    }

    private void closeQuietly(BluetoothSocket socket) {
        if (socket != null) {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    private class AcceptThread extends Thread {
        @Override
        public void run() {
            BluetoothServerSocket localServer = null;
            try {
                localServer = bluetoothAdapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, APP_UUID);
                serverSocket = localServer;
                while (!activityDestroyed) {
                    BluetoothSocket socket = localServer.accept();
                    if (socket != null) {
                        synchronized (MainActivity.this) {
                            serverStarted = false;
                        }
                        onConnected(socket, socket.getRemoteDevice());
                        break;
                    }
                }
            } catch (IOException | SecurityException e) {
                if (!activityDestroyed) {
                    synchronized (MainActivity.this) { serverStarted = false; }
                }
            } finally {
                closeQuietly(localServer);
                serverSocket = null;
            }
        }
    }

    private class ConnectThread extends Thread {
        private final BluetoothDevice device;
        private BluetoothSocket socket;

        ConnectThread(BluetoothDevice device) {
            this.device = device;
        }

        @Override
        public void run() {
            try {
                socket = device.createRfcommSocketToServiceRecord(APP_UUID);
                socket.connect();
                synchronized (MainActivity.this) { serverStarted = false; }
                if (serverSocket != null) closeQuietly(serverSocket);
                onConnected(socket, device);
            } catch (IOException | SecurityException e) {
                closeQuietly(socket);
                onConnectionFailed(e.getMessage() == null ? "Could not connect" : e.getMessage());
            }
        }

        void cancel() {
            closeQuietly(socket);
        }
    }

    private class ConnectedThread extends Thread {
        private final BluetoothSocket socket;
        private final OutputStream output;
        private volatile boolean running = true;

        ConnectedThread(BluetoothSocket socket) {
            this.socket = socket;
            OutputStream stream = null;
            try { stream = socket.getOutputStream(); } catch (IOException ignored) {}
            output = stream;
        }

        @Override
        public void run() {
            try {
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while (running && (line = reader.readLine()) != null) {
                    final String received = line;
                    addChatMessage(received, false);
                }
            } catch (IOException ignored) {
            } finally {
                if (running) onDisconnected();
            }
        }

        boolean write(String message) {
            try {
                if (output == null || !running) return false;
                output.write((message + "\n").getBytes(StandardCharsets.UTF_8));
                output.flush();
                return true;
            } catch (IOException e) {
                cancel();
                onDisconnected();
                return false;
            }
        }

        void cancel() {
            running = false;
            closeQuietly(socket);
        }
    }

    @Override
    protected void onDestroy() {
        activityDestroyed = true;
        try {
            if (bluetoothAdapter != null && hasRequiredPermissions() && bluetoothAdapter.isDiscovering()) {
                bluetoothAdapter.cancelDiscovery();
            }
        } catch (SecurityException ignored) {}
        if (acceptThread != null) acceptThread.interrupt();
        if (connectThread != null) connectThread.cancel();
        if (connectedThread != null) connectedThread.cancel();
        closeQuietly(serverSocket);
        if (receiverRegistered) {
            try { unregisterReceiver(discoveryReceiver); } catch (IllegalArgumentException ignored) {}
            receiverRegistered = false;
        }
        super.onDestroy();
    }
}
