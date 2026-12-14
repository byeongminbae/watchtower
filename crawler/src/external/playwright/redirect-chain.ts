import type { Request } from 'playwright';

export function findRedirectChainUrls(finalRequest: Request): string[] {
  const urls: string[] = [];
  let request: Request | null = finalRequest;
  while (request !== null) {
    urls.push(request.url());
    request = request.redirectedFrom();
  }
  return urls;
}
