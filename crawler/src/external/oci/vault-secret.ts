import { ConfigFileAuthenticationDetailsProvider } from 'oci-common';
import { SecretsClient } from 'oci-secrets';

/** 비밀값 하나에 값 하나를 그대로 저장함 */
export async function readVaultSecret(vaultId: string, secretName: string): Promise<string> {
  const secretsClient = new SecretsClient({
    authenticationDetailsProvider: new ConfigFileAuthenticationDetailsProvider(),
  });
  const response = await secretsClient.getSecretBundleByName({ secretName, vaultId });
  const encodedContent = response.secretBundle.secretBundleContent?.content ?? '';
  return Buffer.from(encodedContent, 'base64').toString('utf8');
}
