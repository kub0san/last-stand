package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class WalletTest {

    @Test
    void balanceStartsAtZero() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        assertEquals(0, wallet.balance(id));
    }

    @Test
    void addIncreasesBalance() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, 100);
        assertEquals(100, wallet.balance(id));
        wallet.add(id, 50);
        assertEquals(150, wallet.balance(id));
    }

    @Test
    void negativeAddDoesNothing() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, -50);
        assertEquals(0, wallet.balance(id));
    }

    @Test
    void zeroAddDoesNothing() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, 0);
        assertEquals(0, wallet.balance(id));
    }

    @Test
    void spendDeducts() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, 100);
        assertTrue(wallet.spend(id, 30));
        assertEquals(70, wallet.balance(id));
    }

    @Test
    void spendRefusesWhenNotEnough() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, 10);
        assertFalse(wallet.spend(id, 20));
        assertEquals(10, wallet.balance(id));
    }

    @Test
    void spendRefusesNegativePrice() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, 10);
        assertFalse(wallet.spend(id, -5));
        assertEquals(10, wallet.balance(id));
    }

    @Test
    void addSaturatesAtMaxValue() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, wallet.balance(id));
        // Adding more should not overflow to negative
        wallet.add(id, 1);
        assertEquals(Integer.MAX_VALUE, wallet.balance(id));
    }

    @Test
    void addNearMaxValueSaturates() {
        Wallet wallet = new Wallet();
        UUID id = UUID.randomUUID();
        wallet.add(id, Integer.MAX_VALUE - 10);
        assertEquals(Integer.MAX_VALUE - 10, wallet.balance(id));
        wallet.add(id, 20);
        assertEquals(Integer.MAX_VALUE, wallet.balance(id));
    }
}
