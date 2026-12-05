import asyncio
import base64
import sys
from unittest.mock import patch

from aiortc import RTCConfiguration, RTCPeerConnection, RTCSessionDescription


async def run():
    config = RTCConfiguration(iceServers=[])
    client = RTCPeerConnection(config)
    server = RTCPeerConnection(config)
    result = asyncio.get_running_loop().create_future()
    payload = bytes(range(256)) * 8

    @server.on("datachannel")
    def echo(channel):
        @channel.on("message")
        def receive(data):
            channel.send(data)

    channel = client.createDataChannel("ReliableDataChannel")

    @channel.on("open")
    def send():
        channel.send(payload)

    @channel.on("message")
    def verify(data):
        if not result.done():
            result.set_result(data)

    try:
        await client.setLocalDescription(await client.createOffer())
        # Suppress the direct route so success requires the advertised relay.
        offer = "\r\n".join(line for line in client.localDescription.sdp.split("\r\n")
                            if not line.startswith("a=candidate:"))
        await server.setRemoteDescription(RTCSessionDescription(offer, "offer"))
        await server.setLocalDescription(await server.createAnswer())
        print(base64.b64encode(server.localDescription.sdp.encode()).decode(), flush=True)
        answer = base64.b64decode(await asyncio.to_thread(sys.stdin.readline)).decode()
        await client.setRemoteDescription(RTCSessionDescription(answer, "answer"))
        assert await asyncio.wait_for(result, 12) == payload
    finally:
        await client.close()
        await server.close()


with patch('aioice.ice.get_host_addresses', return_value=['127.0.0.1']):
    asyncio.run(run())
