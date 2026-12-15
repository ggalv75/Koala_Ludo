package Model;

/** Frozen hashes of the shipped banks immediately before and after PR 38.
 * Used only when a legacy installation lacks per-row version metadata.
 * Do not regenerate when editing questions.json. Unknown content stays local.
 */
final class LegacySeed {
    private LegacySeed() { }

    static boolean matches(int id, String hash) {
        return switch (id) {
            case 1 -> hash.equals("827cbfe70f50684874bd29d0a22c1bea9b10c04a68fe63a3372fea6f3266c12b") ||
                    hash.equals("b8073311f606786ae8fb94c73b3db7fb61281296fcd3ab02cba9979ccdabefc2");
            case 2 -> hash.equals("a4e5797648183c1b396d044f7aa7d7e05fb78abda5dc6a0933d1fe6e8e244484");
            case 3 -> hash.equals("fdc0b26ee9a97f452dbe9d9b0134aea6d34a564be7b8516400a3190364727ed1");
            case 4 -> hash.equals("c7f13a1b4f03562ba479ec07b697f7022b8390dbd7d22af31c77737bb28efc30");
            case 5 -> hash.equals("b722db79e4e5e9f2f6051b823b43560f038adef62ebfb47c84bd736d70bc44e7");
            case 6 -> hash.equals("b99959ae189efe50cb9b2044a7c9f2f8e55f21fc147ab1f9142fe6bf38cd9d31");
            case 7 -> hash.equals("04bf3b35036b12da1ff25e4b0bcd9b0fb5cb2b72befe9ca32e474ecae08d18a7");
            case 8 -> hash.equals("5b5263afcfc15b1455c7d0f439aaa8eb0ca8466c5257c7c82714daf16587271a");
            case 9 -> hash.equals("796531e2675b2b93482bbd34f0bd18c8fa92f6ff274c4b8a308857b2af5e6f42");
            case 10 -> hash.equals("9571c7e1e45f8925762e34f915abb8a5f49b8c47e25060c88ec000502d7fbebc");
            case 11 -> hash.equals("9cc008fc47d90ba07fd14bafc1823f6dae6b4f2eb134ec327fda2ef40ad3a192") ||
                    hash.equals("93ee748333dd5a4afd892ca6394e6e88704a621adb85522a15c39d3c1dcf589a");
            case 12 -> hash.equals("4a11abac503b2ac325fcb623c1aa7e82c7d194f15c8e0b6bbee15683eff0a362");
            case 13 -> hash.equals("59cc9a2d95788cce0363819bcddc599bcff9142a42130d1e3270375e60eb33e5");
            case 14 -> hash.equals("a4302b2bd18c2a5a32efb5f3cf3b005b460291a52bb5cd105c5926df079efd4d") ||
                    hash.equals("47d4fd117a02c55cf21e38620db319223a122611eb2ed82f1a20acc2268d3ea6");
            case 15 -> hash.equals("c94486cedd8183effa4524f9f0b308aa497436dc0f8381243053f38740e75846");
            case 16 -> hash.equals("a8be5662b58f121b9f44ccb592986f300263c0a6456a91f43aedc182cbabfaaa");
            case 17 -> hash.equals("5e42e6d722f3056dbb204eea7e811c468e52368f4d68e49eba375aca2006bcc0");
            case 18 -> hash.equals("2d8ab408072c2f091855cf2a3f7df99c05fb26862cb383256878d35181b5010a") ||
                    hash.equals("279004fb988f04b541c65a47bb5c9af2f675e0ade61cdd09bbf6cd22ff777530");
            case 19 -> hash.equals("30f6da09f4f12444cdc602786d25835ef716903588087499c7bc1bf250534def") ||
                    hash.equals("f4a3c0bf2e7c05632e4847e1c3336e485848ef9805aa8f9b393ddc0d7b2df929");
            case 20 -> hash.equals("2ff8ee1f33185690fdffeb21fac8eb6375a6f0c4def1c60ad9a9db0f9e721aec") ||
                    hash.equals("3d5c9551ddbf331a95b90c8a0b47f30af53f2fd15290cd04de2264dcb0431740");
            case 21 -> hash.equals("cc390a432c8ad7055a66161b124586c58060d7332ecf104ff1936af5bf77109a") ||
                    hash.equals("1d2212751b35222cb8250746014cdc1d9b9d16aed7b3377a6d58a7dec91bdcd8");
            case 22 -> hash.equals("e467be3615bdc36e241ed5b54c5cd3287779f3ba86e5518200291a02a75767af") ||
                    hash.equals("04331b25cc632381e9c663afec4933654195ef2ba8b770197f7280f6894f032f");
            case 23 -> hash.equals("dcb09232cdf19a6d609b389ebf50f0b1befc3974a821c0a5c85e1e0cc1af4cac") ||
                    hash.equals("c30d00fb7f91cc56c71ae919f37daebcbd2d958979eff465ad5e74c0c1293370");
            case 24 -> hash.equals("ece8312a57fc317d263c3c696505afb5022f7c0f96f4bf83dca7c685b866045b") ||
                    hash.equals("19712d472a48b404ee5550d263b9f9f6241ff61d04f2ff6a8415d7d596fb5b57");
            case 25 -> hash.equals("f4d58d84f023d926918a26855dd8c847511d1fc3461a3190927334e56cedee36") ||
                    hash.equals("f77e22cbcc94a3be187918c6a343235f00b8fefd650e8571981d9ff3d3486318");
            case 26 -> hash.equals("0f5a4713c2e67cff180eac50e880d49bf1ddf3bf176bb7bd92aa13978c4d9494") ||
                    hash.equals("562eaef6410ca5ec861878b4ad52fd68367256a6e6a3b80239eb321a7d0a8deb");
            case 27 -> hash.equals("043b9aa595bb82fc49c47bf0169c23abd13e08cf14cce62b92b051e426448f1a") ||
                    hash.equals("ce19436ca178e387e39bc78d58ec79f46696663a683f92a3796f6ac9cba7ae9e");
            case 28 -> hash.equals("0d1a7982256155e3836422f633aef72270a0aa47dca21219aed4c53a8768ba34") ||
                    hash.equals("bb36d067c96bc2453975a8fccb3a0ff0f32dfb1ac2dc2a84c5a9165b0e7b8a9e");
            case 29 -> hash.equals("c4399bd3fae39fb06cbe69946dbac1e609c7b04f3bfc59e577ecec75cf926aee") ||
                    hash.equals("9e3ef2aa00f6a47dd71e74f8c73dd465a7a4b5c3af48a7782c8c8407d624ffe0");
            case 30 -> hash.equals("921755eb962c8b943b560b70430e66e0a5000ea07d601de773abeab620d58a0d") ||
                    hash.equals("09e64cf3aacf85d314298cf2a2b509c7bbe46c57ee52ebe66a1bb30c06e1b1e3");
            case 31 -> hash.equals("e16ec2b1ae2341b4feccec603142ff171700e7676d5e16192f278d100a1e1c8f") ||
                    hash.equals("98b9466eb631201ad90d8e41ee770811242746d43a3af3216b45a2938358da22");
            case 32 -> hash.equals("6610280c7a81a9c1f28ee61702efcbf393e1b7dd1273819aaa0a960af81f3a11") ||
                    hash.equals("8fa0906b1fc5d9c44d40bf9338c118d3526fd4f8c3ff727cb8df933673400dad");
            case 33 -> hash.equals("027ef65b93ba1734f2cb87b1006d86fbbb8f51a47e911923f562bfb9f64e3946") ||
                    hash.equals("e28c6f5cdf398dede32696263051ebf7d54fae9a846b4512051399af32578748");
            case 34 -> hash.equals("98b9466eb631201ad90d8e41ee770811242746d43a3af3216b45a2938358da22") ||
                    hash.equals("7bbcd47d782695a562db4c906b8799a80b4dad6a768f2781e3bc38c5389bddcf");
            case 35 -> hash.equals("543f747f860a31e1e875bbbdec7ad26572af6af0d85307bcab23754fc2da2e0a") ||
                    hash.equals("fc8253c1539996eb7ceec83d9b403f1d32aae6261c5573547a400cee3697beb4");
            case 36 -> hash.equals("0b44eae44ef0ca294cb6e3a814965a95b277a47585fe20f6d2d67a3f51a73fe5") ||
                    hash.equals("64a03f2a53520233bd7ebe86ea52ecf3a14a29dfc113838b91df205a8d6b7a62");
            case 37 -> hash.equals("6cd2b0e478ccbfa74732a5c526b4ef82436178eb0743e48ce4767a3d05b33504") ||
                    hash.equals("0405d78668060144b24fc0a6eb9625fc2982221831fe45bab5c74c6aa4327fcc");
            case 38 -> hash.equals("adb10a1d993248f5c3431161bfa28f1385e30058b5189507bec34299f60735fc") ||
                    hash.equals("1d6b2a8e275e3582f0f2d042a195f6e3746a2eb7c2ab8a3f597a380b1e4e8dd1");
            case 39 -> hash.equals("62bc9a89058b4f87112f1828b3cb7a4e6d301e4614f3cc6d5c2cc455aa65c7aa") ||
                    hash.equals("0099fbce69c8ecd0bb11bb2a52fc4afbd480939d772e8b7acc67c090318be56f");
            case 40 -> hash.equals("e65cbc05321886cb2202747dda1e771fcb2267faebefa824a03b3f9739614ac4") ||
                    hash.equals("8e9bf84e92b81db7b5526bd242fc4756aa867ac9d7d9c4bc6d9561a0d140c520");
            default -> false;
        };
    }
}
