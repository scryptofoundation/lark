package com.sparrowwallet.lark;

import com.sparrowwallet.drongo.Coin;
import com.sparrowwallet.drongo.Network;
import com.sparrowwallet.drongo.protocol.ScriptType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A device is told the script type of the address it signs a message for. That type is read from the path, and it used
 * to be found only for Bitcoin's coin types: a Litecoin SegWit key was signed for as P2PKH, and the Trezor warned of a
 * wrong derivation path.
 */
public class HardwareClientScriptTypeTest {
    private Coin coinBefore;
    private Network networkBefore;

    @BeforeEach
    public void setUp() {
        coinBefore = Coin.get();
        networkBefore = Network.get();
        Network.set(Network.MAINNET);
    }

    @AfterEach
    public void tearDown() {
        Coin.set(coinBefore);
        Network.set(networkBefore);
    }

    @Test
    public void litecoinPaths() {
        Coin.set(Coin.LITECOIN);
        assertEquals(Optional.of(ScriptType.P2WPKH), HardwareClient.scriptTypeOf("m/84'/2'/0'/0/0"));
        assertEquals(Optional.of(ScriptType.P2SH_P2WPKH), HardwareClient.scriptTypeOf("m/49'/2'/3'/1/7"));
        assertEquals(Optional.of(ScriptType.P2PKH), HardwareClient.scriptTypeOf("m/44'/2'/0'/0/0"));
    }

    @Test
    public void dogecoinPaths() {
        Coin.set(Coin.DOGECOIN);
        assertEquals(Optional.of(ScriptType.P2PKH), HardwareClient.scriptTypeOf("m/44'/3'/0'/0/0"));
    }

    @Test
    public void aWalletKeptAtAnotherCoinType() {
        //Wallets made by the single-coin builds derive at 2' whatever the coin
        Coin.set(Coin.DOGECOIN);
        assertEquals(Optional.of(ScriptType.P2PKH), HardwareClient.scriptTypeOf("m/44'/2'/0'/0/0"));
        Coin.set(Coin.LITECOIN);
        assertEquals(Optional.of(ScriptType.P2WPKH), HardwareClient.scriptTypeOf("m/84'/1'/0'/0/0"));
    }

    @Test
    public void aPathOfNoScriptType() {
        Coin.set(Coin.LITECOIN);
        assertEquals(Optional.empty(), HardwareClient.scriptTypeOf("m/0'/0/0"));
        assertEquals(Optional.empty(), HardwareClient.scriptTypeOf("m/1234'/2'/0'/0/0"));
    }
}
