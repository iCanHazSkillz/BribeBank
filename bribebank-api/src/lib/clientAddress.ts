import { isIPv6 } from "node:net";
import type { Request } from "express";

/**
 * Express's "trust proxy" setting. The API sits behind a reverse proxy, so without this every
 * request seems to come from the proxy. `X-Forwarded-For` is believed only from private
 * addresses, where the proxy is, and `req.ip` is the last address in it that isn't private.
 */
export const TRUSTED_PROXIES = ["loopback", "linklocal", "uniquelocal"];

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
