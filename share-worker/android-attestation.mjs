import { Boolean as AsnBoolean, Enumerated, Integer, OctetString, Sequence, Set as AsnSet, fromBER } from "asn1js";
import { Certificate, CertificateChainValidationEngine, CryptoEngine } from "pkijs";
import roots from "./android-attestation-roots.json" with { type: "json" };
import { hex, readBody } from "./share-content.mjs";

const keyDescriptionOid = "1.3.6.1.4.1.11129.2.1.17";
const provisioningOid = "1.3.6.1.4.1.11129.2.1.30";
const revocationUrl = "https://android.googleapis.com/attestation/status";
const revocationLifetimeMs = 60 * 60 * 1000;
const deviceSecurityLevels = new Set([1, 2]);
const decoder = new TextDecoder("utf-8", { fatal: true });
let revocationCache;

function requireValue(ok) {
  if (!ok) throw new Error("Invalid attestation");
}

function decodeBase64(value) {
  requireValue(/^[a-zA-Z0-9+/]+={0,2}$/.test(value) && value.length % 4 === 0);
  return Uint8Array.from(atob(value), character => character.charCodeAt(0));
}

function parse(bytes, type) {
  const { offset, result } = fromBER(bytes);
  requireValue(offset === bytes.byteLength && result instanceof type);
  return result;
}

function children(element, type, count) {
  requireValue(element instanceof type && element.valueBlock.value.length === count);
  return element.valueBlock.value;
}

function octets(element) {
  requireValue(element instanceof OctetString && !element.idBlock.isConstructed);
  return element.valueBlock.valueHexView;
}

function explicit(list, tag) {
  const matches = list.valueBlock.value.filter(item => item.idBlock.tagClass === 3 && item.idBlock.tagNumber === tag);
  requireValue(matches.length === 1 && matches[0].idBlock.isConstructed && matches[0].valueBlock.value.length === 1);
  return matches[0].valueBlock.value[0];
}

function checkKeyDescription(bytes, proof, identity) {
  const [, attestationLevel, , keyLevel, challenge, , software, hardware] = children(parse(bytes, Sequence), Sequence, 8);
  requireValue(attestationLevel instanceof Enumerated && deviceSecurityLevels.has(attestationLevel.valueBlock.valueDec));
  requireValue(keyLevel instanceof Enumerated && deviceSecurityLevels.has(keyLevel.valueBlock.valueDec));
  requireValue(hex(octets(challenge)) === hex(proof.challenge));
  requireValue(software instanceof Sequence && hardware instanceof Sequence);

  const boot = explicit(hardware, 704);
  requireValue(boot instanceof Sequence && [3, 4].includes(boot.valueBlock.value.length));
  const [, locked, state] = boot.valueBlock.value;
  requireValue(locked instanceof AsnBoolean && locked.valueBlock.value &&
    state instanceof Enumerated && state.valueBlock.valueDec === 0);
  const origin = explicit(hardware, 702);
  requireValue(origin instanceof Integer && origin.valueBlock.valueDec === 0);

  const app = parse(octets(explicit(software, 709)), Sequence);
  const [packages, digests] = children(app, Sequence, 2);
  const [packageInfo] = children(packages, AsnSet, 1);
  const [name, version] = children(packageInfo, Sequence, 2);
  requireValue(version instanceof Integer && decoder.decode(octets(name)) === identity.packageName);
  const [certificateDigest] = children(digests, AsnSet, 1);
  requireValue(hex(octets(certificateDigest)) === identity.signingDigest);
}

function ecdsaSignature(der) {
  const integers = children(parse(der, Sequence), Sequence, 2);
  const signature = new Uint8Array(64);
  for (let index = 0; index < integers.length; index++) {
    const integer = integers[index];
    requireValue(integer instanceof Integer);
    let bytes = integer.valueBlock.valueHexView;
    requireValue(bytes.length > 0 && !(bytes[0] & 0x80));
    if (bytes.length > 1 && bytes[0] === 0) {
      requireValue(bytes[1] & 0x80);
      bytes = bytes.subarray(1);
    }
    requireValue(bytes.length <= 32);
    signature.set(bytes, index * 32 + 32 - bytes.length);
  }
  return signature;
}

function certificateId(certificate) {
  return hex(certificate.serialNumber.valueBlock.valueHexView).replace(/^0+/, "") || "0";
}

async function googleRevocations() {
  const now = Date.now();
  if (revocationCache?.expires > now) return revocationCache.entries;
  const response = await fetch(revocationUrl, {
    redirect: "manual",
    signal: AbortSignal.timeout(2500),
    cf: { cacheEverything: true, cacheTtlByStatus: { "200": 3600, "400-599": 0 } },
  });
  if (!response.ok) throw new Error("Attestation status unavailable");
  const { entries } = JSON.parse(await readBody(response, 524288));
  if (!entries || typeof entries !== "object" || Array.isArray(entries) ||
      !Object.keys(entries).length) throw new Error("Invalid attestation status");
  revocationCache = { entries, expires: now + revocationLifetimeMs };
  return entries;
}

export function createAttestationVerifier(identity, trustedRoots = roots, loadRevocations = googleRevocations) {
  return async proof => {
    try {
      const trusted = trustedRoots.map(pem => Certificate.fromBER(decodeBase64(
        pem.replace(/-----BEGIN CERTIFICATE-----|-----END CERTIFICATE-----|\s/g, ""),
      )));
      const supplied = proof.chain.map(value => Certificate.fromBER(decodeBase64(value)));
      const pkix = new CertificateChainValidationEngine({ trustedCerts: trusted, certs: supplied.slice().reverse() });
      const engine = new CryptoEngine({ name: "WebCrypto", crypto });
      const validated = await pkix.verify({}, engine);
      const path = validated.certificatePath;
      requireValue(validated.result && path?.length >= 2);

      const [leaf] = supplied;
      requireValue(hex(path[0].tbsView) === hex(leaf.tbsView));
      const trustedRoot = path.at(-1);
      requireValue(trusted.some(root => hex(root.tbsView) === hex(trustedRoot.tbsView)));
      const extensions = certificate => certificate.extensions ?? [];
      const descriptions = extensions(leaf).filter(ext => ext.extnID === keyDescriptionOid);
      requireValue(descriptions.length === 1 &&
        path.slice(1).every(cert => extensions(cert).every(ext => ext.extnID !== keyDescriptionOid)));
      const provisioning = path.findLastIndex(cert => extensions(cert).some(ext => ext.extnID === provisioningOid));
      requireValue(provisioning === -1 || provisioning === 1);
      checkKeyDescription(octets(descriptions[0].extnValue), proof, identity);

      const spki = leaf.subjectPublicKeyInfo.toSchema().toBER(false);
      const key = await crypto.subtle.importKey("spki", spki, { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
      requireValue(await crypto.subtle.verify(
        { name: "ECDSA", hash: "SHA-256" }, key, ecdsaSignature(decodeBase64(proof.signature)), proof.message,
      ));
      const statuses = await loadRevocations();
      return path.every(certificate => !Object.hasOwn(statuses, certificateId(certificate)));
    } catch {
      return false;
    }
  };
}
