package com.sparrowwallet.lark.trezor;

import com.sparrowwallet.drongo.Coin;
import com.sparrowwallet.drongo.Network;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Trezor firmware names the chain it signs for (common/defs/bitcoin/*.json). Of this app's coins it defines Litecoin,
 * Litecoin Testnet and Dogecoin; a wallet of any other coin must be refused rather than signed as Litecoin.
 */
public class TrezorCoinNameTest {
    @Test
    public void litecoinOnEachNetwork() {
        assertEquals("Litecoin", TrezorDevice.trezorCoinName(Coin.LITECOIN, Network.MAINNET));
        assertEquals("Litecoin Testnet", TrezorDevice.trezorCoinName(Coin.LITECOIN, Network.TESTNET));
    }

    @Test
    public void dogecoinMainnetOnly() {
        assertEquals("Dogecoin", TrezorDevice.trezorCoinName(Coin.DOGECOIN, Network.MAINNET));
        assertNull(TrezorDevice.trezorCoinName(Coin.DOGECOIN, Network.TESTNET));
    }

    @Test
    public void coinsTrezorDoesNotKnowAreRefused() {
        for(Coin coin : new Coin[] {Coin.PEPECOIN, Coin.LUCKYCOIN, Coin.JUNKCOIN, Coin.BELLSCOIN, Coin.DINGOCOIN}) {
            assertNull(TrezorDevice.trezorCoinName(coin, Network.MAINNET), coin.toString());
        }
    }
}
