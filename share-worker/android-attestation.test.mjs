import assert from "node:assert/strict";
import test from "node:test";
import { BitString, Boolean as AsnBoolean, Constructed, Enumerated, Integer, OctetString, Sequence, Set as AsnSet, Utf8String } from "asn1js";
import { AttributeTypeAndValue, BasicConstraints, Certificate, CryptoEngine, Extension } from "pkijs";
import { createAttestationVerifier } from "./android-attestation.mjs";

const encoder = new TextEncoder();
const identity = { packageName: "com.devxrohan.smusic", signingDigest: "19".repeat(32) };
const keyAlgorithm = { name: "ECDSA", namedCurve: "P-256" };
const challenge = new Uint8Array(32).fill(1);
const message = encoder.encode("SMusic test proof");
const engine = new CryptoEngine({ name: "WebCrypto", crypto });

function attestation(locked) {
  const octet = valueHex => new OctetString({ valueHex });
  const integer = value => new Integer({ value });
  const level = value => new Enumerated({ value });
  const seq = (...value) => new Sequence({ value });
  const set = (...value) => new AsnSet({ value });
  const tag = (tagNumber, value) => new Constructed({ idBlock: { tagClass: 3, tagNumber }, value: [value] });
  const application = seq(
    set(seq(octet(encoder.encode(identity.packageName)), integer(9))),
    set(octet(Buffer.from(identity.signingDigest, "hex"))),
  );
  const hardware = seq(
    tag(702, integer(0)),
    tag(704, seq(octet(challenge), new AsnBoolean({ value: locked }), level(0), octet(challenge))),
  );
  return seq(integer(4), level(1), integer(41), level(1), octet(challenge), octet(new Uint8Array()),
    seq(tag(709, octet(application.toBER(false)))), hardware).toBER(false);
}

async function makeCertificate(name, serial, keys, issuer, issuerKey, extensions) {
  const certificate = new Certificate({ version: 2, serialNumber: new Integer({ value: serial }), extensions });
  certificate.subject.typesAndValues.push(new AttributeTypeAndValue({ type: "2.5.4.3", value: new Utf8String({ value: name }) }));
  certificate.issuer = issuer?.subject ?? certificate.subject;
  certificate.notBefore.value = new Date(Date.now() - 3600000);
  certificate.notAfter.value = new Date(Date.now() + 3600000);
  await certificate.subjectPublicKeyInfo.importKey(keys.publicKey, engine);
  await certificate.sign(issuerKey ?? keys.privateKey, "SHA-256", engine);
  return certificate;
}

const b64 = bytes => Buffer.from(bytes).toString("base64");
const certBytes = certificate => b64(certificate.toSchema().toBER(false));
const certExtensions = [
  new Extension({ extnID: "2.5.29.19", critical: true, extnValue: new BasicConstraints({ cA: true }).toSchema().toBER(false) }),
  new Extension({ extnID: "2.5.29.15", critical: true, extnValue: new BitString({ valueHex: Uint8Array.of(6) }).toBER(false) }),
];

async function makeProof(locked) {
  const rootKey = await crypto.subtle.generateKey(keyAlgorithm, true, ["sign", "verify"]);
  const appKey = await crypto.subtle.generateKey(keyAlgorithm, true, ["sign", "verify"]);
  const root = await makeCertificate("Synthetic test root", 1, rootKey, null, null, certExtensions);
  const leaf = await makeCertificate("Synthetic attested key", 2, appKey, root, rootKey.privateKey, [
    new Extension({ extnID: "1.3.6.1.4.1.11129.2.1.17", extnValue: attestation(locked) }),
  ]);
  const raw = new Uint8Array(await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, appKey.privateKey, message));
  const signature = new Sequence({ value: [raw.slice(0, 32), raw.slice(32)].map(valueHex =>
    new Integer({ valueHex }).convertToDER(),
  ) }).toBER(false);
  const rootValue = certBytes(root);
  return { rootValue, proof: { chain: [certBytes(leaf), rootValue], signature: b64(signature), challenge, message } };
}

test("checks PKIX chain, app signing digest, challenge, proof of possession, and revocation", async () => {
  const { rootValue, proof } = await makeProof(true);
  const verify = createAttestationVerifier(identity, [rootValue], async () => ({}));
  assert.equal(await verify(proof), true);
  assert.equal(await verify({ ...proof, challenge: new Uint8Array(32) }), false);
  assert.equal(await verify({ ...proof, message: encoder.encode("A different message") }), false);
  assert.equal(await createAttestationVerifier({ ...identity, signingDigest: "99".repeat(32) }, [rootValue], async () => ({}))(proof), false);
  assert.equal(await createAttestationVerifier(identity, [rootValue], async () => ({ "2": { status: "REVOKED" } }))(proof), false);
  assert.equal(await createAttestationVerifier(identity, undefined, async () => ({}))(proof), false);
});

test("rejects a valid test certificate chain when verified boot is unlocked", async () => {
  const { rootValue, proof } = await makeProof(false);
  assert.equal(await createAttestationVerifier(identity, [rootValue], async () => ({}))(proof), false);
});
