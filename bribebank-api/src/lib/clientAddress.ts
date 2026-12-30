import { BlockList, isIPv6 } from "node:net";
import type { Request } from "express";

const PRIVATE_NETWORKS = new BlockList();
PRIVATE_NETWORKS.addSubnet("127.0.0.0", 8);
PRIVATE_NETWORKS.addSubnet("10.0.0.0", 8);
PRIVATE_NETWORKS.addSubnet("172.16.0.0", 12);
PRIVATE_NETWORKS.addSubnet("192.168.0.0", 16);
PRIVATE_NETWORKS.addAddress("::1", "ipv6");
PRIVATE_NETWORKS.addSubnet("fc00::", 7, "ipv6");

/**
 * Express's "trust proxy" setting. The API sits behind a reverse proxy, so without this every
 * request seems to come from the proxy.
 *
 * Only the machine that connects to the API (hop 0) is believed, and only from a private
 * address. That makes `req.ip` the last address in `X-Forwarded-For`, the one the proxy added
 * itself. Trusting private addresses further back would let anyone on the home network make up
 * the address they're counted by.
 */
export function trustNearestProxy(address: string, hop: number): boolean {
  if (hop !== 0) return false;
  const ipv4 = address.replace(/^::ffff:(?=\d+\.)/i, "");
  return PRIVATE_NETWORKS.check(ipv4, isIPv6(ipv4) ? "ipv6" : "ipv4");
}

/**
 * The caller's address, for counting attempts. An IPv6 address is cut to its /64 network,
 * because one connection usually has a whole /64 to pick addresses from.
 */
export function clientAddress(req: Request): string {
  const ip = req.ip || "unknown-ip";
  if (!isIPv6(ip)) return ip;

  const mappedIpv4 = /^::ffff:(\d+\.\d+\.\d+\.\d+)$/i.exec(ip);
  if (mappedIpv4) return mappedIpv4[1];

  const [head, tail] = ip.split("%")[0].split("::");
  const groups = head ? head.split(":") : [];
  if (tail !== undefined) {
    const tailGroups = tail ? tail.split(":") : [];
    while (groups.length + tailGroups.length < 8) groups.push("0");
    groups.push(...tailGroups);
  }
  return `${groups.slice(0, 4).map((g) => parseInt(g, 16).toString(16)).join(":")}::/64`;
}
