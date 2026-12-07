package com.sparrowwallet.lark;

import com.sparrowwallet.drongo.Coin;
import com.sparrowwallet.drongo.ExtendedKey;
import com.sparrowwallet.drongo.KeyDerivation;
import com.sparrowwallet.drongo.Network;
import com.sparrowwallet.drongo.crypto.ChildNumber;
import com.sparrowwallet.drongo.crypto.ECKey;
import com.sparrowwallet.drongo.policy.PolicyType;
import com.sparrowwallet.drongo.protocol.Script;
import com.sparrowwallet.drongo.protocol.ScriptType;
import com.sparrowwallet.drongo.protocol.Sha256Hash;
import com.sparrowwallet.drongo.protocol.Transaction;
import com.sparrowwallet.drongo.psbt.PSBT;
import com.sparrowwallet.drongo.psbt.PSBTInput;
import com.sparrowwallet.drongo.wallet.DeterministicSeed;
import com.sparrowwallet.drongo.wallet.Keystore;
import com.sparrowwallet.lark.trezor.PassphraseUI;
import com.sparrowwallet.lark.trezor.TrezorDevice;
import com.sparrowwallet.lark.trezor.UdpTransport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Runs the Trezor client against a Trezor emulator loaded with the public SLIP-14 test seed. What the device returns is
 * compared with what drongo derives from the same seed, and its signatures are verified by drongo.
 *
 * Skipped unless LARK_TREZOR_EMULATOR names the emulator, e.g. 127.0.0.1:21324. The emulator must confirm its own
 * prompts (testnet-infra/hw-emulators in the workspace does). USB enumeration is not covered: the emulator has none.
 */
@EnabledIfEnvironmentVariable(named = "LARK_TREZOR_EMULATOR", matches = ".+:\\d+")
public class EmulatorTrezorTest {
    private static final String MNEMONIC = "all all all all all all all all all all all all";

    private Coin coinBefore;
    private Network networkBefore;
    private EmulatorTrezorClient client;

    @BeforeEach
    public void setUp() {
        coinBefore = Coin.get();
        networkBefore = Network.get();
        Network.set(Network.MAINNET);
        client = new EmulatorTrezorClient(System.getenv("LARK_TREZOR_EMULATOR"));
    }

    @AfterEach
    public void tearDown() {
        Coin.set(coinBefore);
        Network.set(networkBefore);
    }

    @Test
    public void litecoinNativeSegwit() throws Exception {
        Coin.set(Coin.LITECOIN);
        assertAccount("m/84'/2'/0'", ScriptType.P2WPKH, "ltc1");
        assertSigns("m/84'/2'/0'", ScriptType.P2WPKH);
        assertSignsMessage("m/84'/2'/0'");
    }

    @Test
    public void litecoinNestedSegwit() throws Exception {
        Coin.set(Coin.LITECOIN);
        assertAccount("m/49'/2'/0'", ScriptType.P2SH_P2WPKH, "M");
        assertSigns("m/49'/2'/0'", ScriptType.P2SH_P2WPKH);
        assertSignsMessage("m/49'/2'/0'");
    }

    /**
     * Trezor's Litecoin definition has no Taproot. The firmware gives the account key at m/86'/2'/0', but answers
     * "Forbidden key path" when asked to show an address there, so a Litecoin Taproot wallet cannot use a Trezor.
     */
    @Test
    public void litecoinTaprootAddressIsRefusedByTheFirmware() throws Exception {
        Coin.set(Coin.LITECOIN);
        Keystore expected = expected("m/86'/2'/0'");
        assertArrayEquals(expected.getExtendedPublicKey().getKey().getPubKey(), client.getPubKeyAtPath("m/86'/2'/0'").getKey().getPubKey());
        DeviceException e = assertThrows(DeviceException.class, () -> client.displaySinglesigAddress("m/86'/2'/0'/0/0", ScriptType.P2TR));
        assertTrue(e.getMessage().contains("Forbidden key path"), e.getMessage());
    }

    @Test
    public void litecoinLegacy() throws Exception {
        Coin.set(Coin.LITECOIN);
        assertAccount("m/44'/2'/0'", ScriptType.P2PKH, "L");
        assertSigns("m/44'/2'/0'", ScriptType.P2PKH);
        assertSignsMessage("m/44'/2'/0'");
    }

    @Test
    public void dogecoinLegacy() throws Exception {
        Coin.set(Coin.DOGECOIN);
        assertAccount("m/44'/3'/0'", ScriptType.P2PKH, "D");
        assertSigns("m/44'/3'/0'", ScriptType.P2PKH);
        assertSignsMessage("m/44'/3'/0'");
    }

    @Test
    public void aCoinTrezorDoesNotKnowIsRefused() {
        Coin.set(Coin.PEPECOIN);
        assertThrows(DeviceException.class, () -> client.getPubKeyAtPath("m/44'/3434'/0'"));
    }

    private void assertAccount(String accountPath, ScriptType scriptType, String addressPrefix) throws Exception {
        Keystore expected = expected(accountPath);

        ExtendedKey fromDevice = client.getPubKeyAtPath(accountPath);
        assertArrayEquals(expected.getExtendedPublicKey().getKey().getPubKey(), fromDevice.getKey().getPubKey(), "account public key at " + accountPath);
        assertArrayEquals(expected.getExtendedPublicKey().getKey().getChainCode(), fromDevice.getKey().getChainCode(), "account chain code at " + accountPath);
        assertEquals(expected.getKeyDerivation().getMasterFingerprint(), client.fingerprint());

        ECKey firstKey = child(expected, 0, 0);
        String expectedAddress = scriptType.getAddress(PolicyType.SINGLE_HD, firstKey).toString();
        assertTrue(expectedAddress.startsWith(addressPrefix), expectedAddress);
        assertEquals(expectedAddress, client.displaySinglesigAddress(accountPath + "/0/0", scriptType));
    }

    private void assertSigns(String accountPath, ScriptType scriptType) throws Exception {
        Keystore expected = expected(accountPath);
        String fingerprint = expected.getKeyDerivation().getMasterFingerprint();
        ECKey spendKey = child(expected, 0, 0);
        ECKey changeKey = child(expected, 1, 0);
        ECKey payeeKey = child(expected, 0, 9);

        byte[] fundingPrevHash = new byte[32];
        Arrays.fill(fundingPrevHash, (byte)0x11);
        Transaction funding = new Transaction();
        funding.addInput(Sha256Hash.wrap(fundingPrevHash), 0, new Script(new byte[0]));
        funding.addOutput(100_000_000L, scriptType.getOutputScript(PolicyType.SINGLE_HD, spendKey));

        Transaction spend = new Transaction();
        spend.addInput(funding.getTxId(), 0, new Script(new byte[0]));
        spend.addOutput(60_000_000L, scriptType.getOutputScript(PolicyType.SINGLE_HD, payeeKey));
        spend.addOutput(39_990_000L, scriptType.getOutputScript(PolicyType.SINGLE_HD, changeKey));

        PSBT psbt = new PSBT(spend);
        PSBTInput psbtInput = psbt.getPsbtInputs().get(0);
        psbtInput.setNonWitnessUtxo(funding);
        if(scriptType != ScriptType.P2PKH) {
            psbtInput.setWitnessUtxo(funding.getOutputs().get(0));
        }
        if(scriptType == ScriptType.P2SH_P2WPKH) {
            psbtInput.setRedeemScript(ScriptType.P2WPKH.getOutputScript(PolicyType.SINGLE_HD, spendKey));
            psbt.getPsbtOutputs().get(1).setRedeemScript(ScriptType.P2WPKH.getOutputScript(PolicyType.SINGLE_HD, changeKey));
        }
        psbtInput.getDerivedPublicKeys().put(spendKey, new KeyDerivation(fingerprint, accountPath + "/0/0"));
        psbt.getPsbtOutputs().get(1).getDerivedPublicKeys().put(changeKey, new KeyDerivation(fingerprint, accountPath + "/1/0"));

        //Through the wire format, as the app hands it over
        PSBT signed = client.signTransaction(new PSBT(psbt.serialize()));

        PSBTInput signedInput = signed.getPsbtInputs().get(0);
        assertTrue(signedInput.getPartialSignatures().keySet().stream().anyMatch(key -> Arrays.equals(key.getPubKey(), spendKey.getPubKey())),
                "no signature for the spending key from " + accountPath);
        signed.verifySignatures();
    }

    private void assertSignsMessage(String accountPath) throws Exception {
        ECKey firstKey = child(expected(accountPath), 0, 0);
        String message = "Sparrow-Scrypt emulator test";
        String signature = client.signMessage(message, accountPath + "/0/0");
        firstKey.verifyMessage(message, signature, Coin.get().getSignedMessageHeader());
    }

    private static ECKey child(Keystore account, int chain, int index) {
        ExtendedKey xpub = account.getExtendedPublicKey();
        return xpub.getKey(List.of(xpub.getKeyChildNumber(), new ChildNumber(chain), new ChildNumber(index)));
    }

    private static Keystore expected(String accountPath) throws Exception {
        DeterministicSeed seed = new DeterministicSeed(MNEMONIC, "", 0, DeterministicSeed.Type.BIP39);
        return Keystore.fromSeed(seed, PolicyType.SINGLE_HD, KeyDerivation.parsePath(accountPath));
    }

    private static class EmulatorTrezorClient extends TrezorClient {
        private final String host;
        private final int port;

        EmulatorTrezorClient(String address) {
            super(null);
            this.host = address.substring(0, address.lastIndexOf(':'));
            this.port = Integer.parseInt(address.substring(address.lastIndexOf(':') + 1));
        }

        @Override
        protected TrezorDevice openDevice() throws DeviceException {
            UdpTransport transport = new UdpTransport(host, port);
            if(!transport.ping()) {
                transport.close();
                throw new DeviceException("No Trezor emulator at " + host + ":" + port);
            }
            return new TrezorDevice(transport, new PassphraseUI(""), null, null);
        }
    }
}
