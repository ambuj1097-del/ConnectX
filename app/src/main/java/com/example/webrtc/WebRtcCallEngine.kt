package com.example.webrtc

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

enum class WebRtcConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    FAILED
}

class WebRtcCallEngine(private val appContext: Context) {

    interface Listener {
        fun onLocalIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String)
        fun onConnectionStateChanged(state: WebRtcConnectionState, errorReason: String? = null)
    }

    private var listener: Listener? = null
    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null

    private var localSink: VideoSink? = null
    private var remoteSink: VideoSink? = null

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    val eglContext: EglBase.Context
        get() {
            ensureFactoryInitialized()
            return eglBase!!.eglBaseContext
        }

    fun setListener(callListener: Listener?) {
        listener = callListener
    }

    @Synchronized
    private fun ensureFactoryInitialized() {
        if (eglBase == null) {
            eglBase = EglBase.create()
        }
        if (peerConnectionFactory == null) {
            val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(initOptions)

            val audioModule = JavaAudioDeviceModule.builder(appContext).createAudioDeviceModule()
            val encoderFactory = DefaultVideoEncoderFactory(eglBase!!.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglBase!!.eglBaseContext)

            peerConnectionFactory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioModule)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()

            audioModule.release()
        }
    }

    fun startSession(isVideo: Boolean): Boolean {
        return try {
            closeSessionResources()
            ensureFactoryInitialized()
            hasRemoteDescription = false
            pendingRemoteCandidates.clear()

            val factory = peerConnectionFactory ?: return false
            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                iceTransportsType = PeerConnection.IceTransportsType.ALL
            }

            val pc = factory.createPeerConnection(rtcConfig, PeerObserver()) ?: return false
            peerConnection = pc

            // Audio track
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            val aSource = factory.createAudioSource(audioConstraints)
            audioSource = aSource
            val aTrack = factory.createAudioTrack("connectx_audio", aSource).apply { setEnabled(true) }
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("connectx_stream"))

            // Video track if video call
            if (isVideo) {
                startLocalVideoCapture(factory, pc)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start WebRTC session", e)
            false
        }
    }

    private fun startLocalVideoCapture(factory: PeerConnectionFactory, pc: PeerConnection) {
        val enumerator = Camera2Enumerator(appContext)
        val deviceNames = enumerator.deviceNames
        val chosenDevice = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: deviceNames.firstOrNull()
        if (chosenDevice == null) {
            Log.w(TAG, "No camera device found on this phone")
            return
        }

        val capturer = enumerator.createCapturer(chosenDevice, null) ?: return
        val textureHelper = SurfaceTextureHelper.create("ConnectXCapture", eglBase!!.eglBaseContext)
        val vSource = factory.createVideoSource(capturer.isScreencast)
        capturer.initialize(textureHelper, appContext, vSource.capturerObserver)
        try {
            capturer.startCapture(720, 1280, 30)
        } catch (e: Exception) {
            Log.w(TAG, "Camera capture fallback 640x480", e)
            try {
                capturer.startCapture(640, 480, 24)
            } catch (_: Exception) {
            }
        }

        val vTrack = factory.createVideoTrack("connectx_video", vSource).apply {
            setEnabled(true)
            localSink?.let { addSink(it) }
        }

        videoCapturer = capturer
        surfaceTextureHelper = textureHelper
        videoSource = vSource
        localVideoTrack = vTrack
        pc.addTrack(vTrack, listOf("connectx_stream"))
    }

    suspend fun createOffer(): Result<String> {
        val pc = peerConnection ?: return Result.failure(IllegalStateException("PeerConnection not initialized"))
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (localVideoTrack != null) "true" else "false"))
        }
        val deferred = CompletableDeferred<Result<String>>()
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) {
                    deferred.complete(Result.failure(IllegalStateException("Null offer SDP")))
                    return
                }
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        deferred.complete(Result.success(sdp.description))
                    }

                    override fun onSetFailure(error: String?) {
                        deferred.complete(Result.failure(IllegalStateException(error ?: "Failed to set local offer")))
                    }
                }, sdp)
            }

            override fun onCreateFailure(error: String?) {
                deferred.complete(Result.failure(IllegalStateException(error ?: "Failed to create offer")))
            }
        }, constraints)
        return deferred.await()
    }

    suspend fun acceptOfferAndCreateAnswer(offerSdp: String): Result<String> {
        val pc = peerConnection ?: return Result.failure(IllegalStateException("PeerConnection not initialized"))
        val remoteSet = CompletableDeferred<Result<Unit>>()
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)

        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                hasRemoteDescription = true
                flushPendingCandidates(pc)
                remoteSet.complete(Result.success(Unit))
            }

            override fun onSetFailure(error: String?) {
                remoteSet.complete(Result.failure(IllegalStateException(error ?: "Failed to set remote offer")))
            }
        }, remoteDesc)

        val setResult = remoteSet.await()
        if (setResult.isFailure) {
            return Result.failure(setResult.exceptionOrNull()!!)
        }

        val answerDeferred = CompletableDeferred<Result<String>>()
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (localVideoTrack != null) "true" else "false"))
        }
        pc.createAnswer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) {
                    answerDeferred.complete(Result.failure(IllegalStateException("Null answer SDP")))
                    return
                }
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        answerDeferred.complete(Result.success(sdp.description))
                    }

                    override fun onSetFailure(error: String?) {
                        answerDeferred.complete(Result.failure(IllegalStateException(error ?: "Failed to set local answer")))
                    }
                }, sdp)
            }

            override fun onCreateFailure(error: String?) {
                answerDeferred.complete(Result.failure(IllegalStateException(error ?: "Failed to create answer")))
            }
        }, constraints)
        return answerDeferred.await()
    }

    suspend fun setRemoteAnswer(answerSdp: String): Result<Unit> {
        val pc = peerConnection ?: return Result.failure(IllegalStateException("PeerConnection not initialized"))
        if (hasRemoteDescription) return Result.success(Unit)
        val deferred = CompletableDeferred<Result<Unit>>()
        val desc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                hasRemoteDescription = true
                flushPendingCandidates(pc)
                deferred.complete(Result.success(Unit))
            }

            override fun onSetFailure(error: String?) {
                deferred.complete(Result.failure(IllegalStateException(error ?: "Failed to apply remote answer")))
            }
        }, desc)
        return deferred.await()
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        val pc = peerConnection
        if (pc != null && hasRemoteDescription) {
            pc.addIceCandidate(ice)
        } else {
            pendingRemoteCandidates.add(ice)
        }
    }

    private fun flushPendingCandidates(pc: PeerConnection) {
        val copy = pendingRemoteCandidates.toList()
        pendingRemoteCandidates.clear()
        copy.forEach { pc.addIceCandidate(it) }
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setVideoEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(null)
    }

    fun attachLocalSink(sink: VideoSink?) {
        localSink?.let { old -> localVideoTrack?.removeSink(old) }
        localSink = sink
        if (sink != null) {
            localVideoTrack?.addSink(sink)
        }
    }

    fun attachRemoteSink(sink: VideoSink?) {
        remoteSink?.let { old -> remoteVideoTrack?.removeSink(old) }
        remoteSink = sink
        if (sink != null) {
            remoteVideoTrack?.addSink(sink)
        }
    }

    @Synchronized
    fun closeSessionResources() {
        hasRemoteDescription = false
        pendingRemoteCandidates.clear()

        try {
            localSink?.let { localVideoTrack?.removeSink(it) }
            remoteSink?.let { remoteVideoTrack?.removeSink(it) }
        } catch (_: Exception) {
        }
        remoteVideoTrack = null

        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Exception) {
        }
        videoCapturer = null

        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Exception) {
        }
        surfaceTextureHelper = null

        try {
            localVideoTrack?.dispose()
        } catch (_: Exception) {
        }
        localVideoTrack = null

        try {
            videoSource?.dispose()
        } catch (_: Exception) {
        }
        videoSource = null

        try {
            localAudioTrack?.dispose()
        } catch (_: Exception) {
        }
        localAudioTrack = null

        try {
            audioSource?.dispose()
        } catch (_: Exception) {
        }
        audioSource = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null
    }

    @Synchronized
    fun release() {
        closeSessionResources()
        localSink = null
        remoteSink = null
        try {
            peerConnectionFactory?.dispose()
        } catch (_: Exception) {
        }
        peerConnectionFactory = null
        try {
            eglBase?.release()
        } catch (_: Exception) {
        }
        eglBase = null
    }

    private inner class PeerObserver : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED -> {
                    listener?.onConnectionStateChanged(WebRtcConnectionState.CONNECTED)
                }
                PeerConnection.IceConnectionState.DISCONNECTED -> {
                    listener?.onConnectionStateChanged(
                        WebRtcConnectionState.DISCONNECTED,
                        "Connection interrupted. Trying to reconnect..."
                    )
                }
                PeerConnection.IceConnectionState.FAILED -> {
                    listener?.onConnectionStateChanged(
                        WebRtcConnectionState.FAILED,
                        "Network error: unable to establish peer connection."
                    )
                }
                else -> Unit
            }
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            when (newState) {
                PeerConnection.PeerConnectionState.CONNECTING -> {
                    listener?.onConnectionStateChanged(WebRtcConnectionState.CONNECTING)
                }
                PeerConnection.PeerConnectionState.CONNECTED -> {
                    listener?.onConnectionStateChanged(WebRtcConnectionState.CONNECTED)
                }
                PeerConnection.PeerConnectionState.DISCONNECTED -> {
                    listener?.onConnectionStateChanged(
                        WebRtcConnectionState.DISCONNECTED,
                        "Call connection lost"
                    )
                }
                PeerConnection.PeerConnectionState.FAILED -> {
                    listener?.onConnectionStateChanged(
                        WebRtcConnectionState.FAILED,
                        "Network error: WebRTC ICE connection failed."
                    )
                }
                else -> Unit
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

        override fun onIceCandidate(candidate: IceCandidate?) {
            if (candidate != null) {
                listener?.onLocalIceCandidate(
                    sdpMid = candidate.sdpMid ?: "0",
                    sdpMLineIndex = candidate.sdpMLineIndex,
                    candidate = candidate.sdp
                )
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

        override fun onAddStream(stream: MediaStream?) {
            val track = stream?.videoTracks?.firstOrNull() ?: return
            remoteVideoTrack = track
            remoteSink?.let { track.addSink(it) }
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track() as? VideoTrack ?: return
            remoteVideoTrack = track
            remoteSink?.let { track.addSink(it) }
        }

        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track() as? VideoTrack ?: return
            remoteVideoTrack = track
            remoteSink?.let { track.addSink(it) }
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    companion object {
        private const val TAG = "WebRtcCallEngine"
    }
}
