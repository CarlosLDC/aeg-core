package com.aeg.core.tools.mqtt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.junit.jupiter.api.Test;

import com.aeg.core.enajenacion.mqtt.EnajenacionProtocolException;
import com.fasterxml.jackson.databind.ObjectMapper;

class BrokerMigrationLegacyClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void closesClientWhenConnectThrowsInterruptedMqttException() throws Exception {
        MqttClient mockClient = mock(MqttClient.class);
        when(mockClient.isConnected()).thenReturn(false);
        doThrow(new MqttException(new InterruptedException("cancelled")))
                .when(mockClient).connect(any(MqttConnectOptions.class));

        BrokerMigrationLegacyClient legacyClient = new BrokerMigrationLegacyClient(objectMapper) {
            @Override
            MqttClient createClient(String broker, String clientId) {
                return mockClient;
            }
        };

        try {
            assertThrows(
                    EnajenacionProtocolException.class,
                    () -> legacyClient.publishAndAwaitItem(
                            "3CDC7577FD10", "{\"cmd\":\"StaInf\"}", "StaInf", 5));
            assertTrue(Thread.currentThread().isInterrupted());
            verify(mockClient).disconnectForcibly(anyLong(), anyLong());
            verify(mockClient).close(true);
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void retriesCloseWhenPahoReportsConnectInProgress() throws Exception {
        MqttClient mockClient = mock(MqttClient.class);
        doThrow(new MqttException(MqttException.REASON_CODE_CONNECT_IN_PROGRESS))
                .doNothing()
                .when(mockClient).close(true);

        BrokerMigrationLegacyClient.closeQuietly(mockClient);

        verify(mockClient, times(2)).disconnectForcibly(anyLong(), anyLong());
        verify(mockClient, times(2)).close(true);
    }

    @Test
    void skipsCreatingClientWhenThreadAlreadyInterrupted() {
        AtomicInteger createCount = new AtomicInteger();
        BrokerMigrationLegacyClient legacyClient = new BrokerMigrationLegacyClient(objectMapper) {
            @Override
            MqttClient createClient(String broker, String clientId) {
                createCount.incrementAndGet();
                return mock(MqttClient.class);
            }
        };

        Thread.currentThread().interrupt();
        try {
            assertThrows(
                    EnajenacionProtocolException.class,
                    () -> legacyClient.publishAndAwaitItem(
                            "3CDC7577FD10", "{\"cmd\":\"StaInf\"}", "StaInf", 5));
            assertEquals(0, createCount.get());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void closesClientWhenFireAndForgetConnectFails() throws Exception {
        MqttClient mockClient = mock(MqttClient.class);
        doThrow(new MqttException(MqttException.REASON_CODE_CLIENT_TIMEOUT))
                .when(mockClient).connect(any(MqttConnectOptions.class));
        doNothing().when(mockClient).close(true);

        BrokerMigrationLegacyClient legacyClient = new BrokerMigrationLegacyClient(objectMapper) {
            @Override
            MqttClient createClient(String broker, String clientId) {
                return mockClient;
            }
        };

        assertThrows(
                EnajenacionProtocolException.class,
                () -> legacyClient.publishFireAndForget("3CDC7577FD10", "{\"cmd\":\"resetMF\"}"));
        verify(mockClient).disconnectForcibly(anyLong(), anyLong());
        verify(mockClient).close(true);
    }
}
