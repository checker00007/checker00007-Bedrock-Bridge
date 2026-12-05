import asyncio
import base64
import sys
import logging
from unittest.mock import patch

from aiortc import RTCConfiguration, RTCPeerConnection, RTCSessionDescription


async def run():
    logging.basicConfig(level=logging.INFO)
    logging.getLogger('aiortc.rtcdtlstransport').setLevel(logging.DEBUG)
    logging.getLogger('aiortc.rtcsctptransport').setLevel(logging.DEBUG)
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

    server.createDataChannel("fixture-control", negotiated=True, id=100)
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
        gatherer = server.sctp.transport.transport.iceGatherer
        await gatherer.gather()
        candidate = next(c for c in gatherer.getLocalCandidates() if c.ip == "127.0.0.1")
        print(candidate.port, flush=True)
        print(base64.b64encode(client.localDescription.sdp.encode()).decode(), flush=True)
        offer = base64.b64decode(await asyncio.to_thread(sys.stdin.readline)).decode()
        await server.setRemoteDescription(RTCSessionDescription(offer, "offer"))
        await server.setLocalDescription(await server.createAnswer())
        answer_sdp = server.localDescription.sdp
        assert "a=candidate:" in answer_sdp, "Server gathered no host candidate"
        print(base64.b64encode(answer_sdp.encode()).decode(), flush=True)
        answer = base64.b64decode(await asyncio.to_thread(sys.stdin.readline)).decode()
        await client.setRemoteDescription(RTCSessionDescription(answer, "answer"))
        assert await asyncio.wait_for(result, 12) == payload
    finally:
        await client.close()
        await server.close()


with patch('aioice.ice.get_host_addresses', return_value=['127.0.0.1']):
    asyncio.run(run())
