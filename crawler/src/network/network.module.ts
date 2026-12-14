import { Module } from '@nestjs/common';
import { DnsResolver } from './dns-resolver.js';
import { InternalNetworkIsolationCheck } from './internal-network-isolation-check.js';

@Module({
  providers: [DnsResolver, InternalNetworkIsolationCheck],
  exports: [DnsResolver],
})
export class NetworkModule {}
