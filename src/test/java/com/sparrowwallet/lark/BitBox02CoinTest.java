package com.sparrowwallet.lark;

import com.sparrowwallet.drongo.Coin;
import com.sparrowwallet.drongo.Network;
import com.sparrowwallet.lark.bitbox02.generated.Btc;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class BitBox02CoinTest {
    /**
     * The BitBox02 used to be told it was signing Bitcoin (BTC/TBTC) whatever the wallet held. Its firmware knows
     * Litecoin, so Litecoin wallets must say so.
     */
    @Test
    public void litecoinWalletsUseTheDevicesLitecoinCoin() {
        Assertions.assertEquals(Btc.BTCCoin.LTC, BitBox02Client.bitBox02Coin(Coin.LITECOIN, Network.MAINNET));
        Assertions.assertEquals(Btc.BTCCoin.TLTC, BitBox02Client.bitBox02Coin(Coin.LITECOIN, Network.TESTNET));
    }

    @Test
    public void coinsTheFirmwareDoesNotKnowHaveNoBitBox02Coin() {
        for(Coin coin : new Coin[]{Coin.DOGECOIN, Coin.PEPECOIN, Coin.LUCKYCOIN, Coin.BELLSCOIN, Coin.DINGOCOIN, Coin.JUNKCOIN}) {
            Assertions.assertNull(BitBox02Client.bitBox02Coin(coin, Network.MAINNET), coin.toString());
        }
    }
}
