package com.cortex.engine.stub

import android.net.VpnService

/**
 * Placeholder endpoint for the per-slot VPN.
 *
 * The engine routes traffic by uid; this service only owns the tun device so
 * that the routing policy stays in the engine, not in the UI.
 */
class ProxyVpnService : VpnService()
