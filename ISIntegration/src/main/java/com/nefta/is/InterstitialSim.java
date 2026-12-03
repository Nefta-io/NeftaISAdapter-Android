package com.nefta.is;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TableLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.ironsource.adapters.custom.nefta.NeftaCustomAdapter;
import com.ironsource.em;
import com.ironsource.mediationsdk.impressionData.ImpressionData;
import com.nefta.debug.Callback;
import com.nefta.debug.NDebug;
import com.nefta.sdk.AdInsight;
import com.nefta.sdk.Insights;
import com.nefta.sdk.NeftaPlugin;
import com.unity3d.mediation.LevelPlayAdError;
import com.unity3d.mediation.LevelPlayAdInfo;
import com.unity3d.mediation.LevelPlayAdSize;
import com.unity3d.mediation.impression.LevelPlayImpressionData;
import com.unity3d.mediation.interstitial.LevelPlayInterstitialAd;
import com.unity3d.mediation.interstitial.LevelPlayInterstitialAdListener;

import org.json.JSONException;
import org.json.JSONObject;

public class InterstitialSim extends TableLayout {

    private enum State {
        Idle,
        LoadingWithInsights,
        Loading,
        Ready,
        Shown
    }

    private class Track implements LevelPlayInterstitialAdListener {
        public final String _adUnitId;
        public SLevelPlayInterstitialAd _interstitial;
        public State _state = State.Idle;
        public AdInsight _insight;
        public double _revenue;

        public Track(String adUnitId) {
            _adUnitId = adUnitId;
        }

        @Override
        public void onAdLoadFailed(@NonNull LevelPlayAdError error) {
            NeftaCustomAdapter.OnExternalMediationRequestFailed(error);

            Log("Load failed : "+ _adUnitId + ": "+ error);

            _interstitial = null;
            OnLoadFail();
        }

        public void OnLoadFail() {
            RetryLoad();

            OnTrackLoad(false);
        }

        @Override
        public void onAdLoaded(@NonNull LevelPlayAdInfo adInfo) {
            NeftaCustomAdapter.OnExternalMediationRequestLoaded(adInfo);

            Log("Loaded " + _adUnitId + " at: "+ adInfo.getRevenue());

            _insight = null;
            _revenue = adInfo.getRevenue();
            _state = State.Ready;

            OnTrackLoad(true);
        }

        private void RetryLoad() {
            _handler.postDelayed(() -> {
                _state = State.Idle;
                RetryLoadTracks();
            }, (int)(NeftaCustomAdapter.GetRetryDelayInSeconds(_insight, _adUnitId) * 1000));
        }

        @Override
        public void onAdClicked(@NonNull LevelPlayAdInfo adInfo) {
            NeftaCustomAdapter.OnExternalMediationClick(adInfo);

            Log("onAdClicked " + adInfo);
        }

        @Override
        public void onAdDisplayFailed(@NonNull LevelPlayAdError error, @NonNull LevelPlayAdInfo info) {
            Log("onAdDisplayFailed = " + info + ": " + error);

            _state = State.Idle;
            RetryLoadTracks();
        }

        @Override
        public void onAdDisplayed(@NonNull LevelPlayAdInfo adInfo) {
            Log("onAdDisplayed " + adInfo);
        }

        @Override
        public void onAdClosed(@NonNull LevelPlayAdInfo adInfo) {
            Log("onAdClosed " + adInfo);

            _state = State.Idle;
            RetryLoadTracks();
        }

        @Override
        public void onAdInfoChanged(@NonNull LevelPlayAdInfo adInfo) {
            Log("onAdInfoChanged " + adInfo);
        }
    }

    private Track _trackA;
    private Track _trackB;
    private boolean _isFirstRequest = true;
    private boolean _isFirstResponseReceived = false;

    private Activity _activity;
    private Switch _loadSwitch;
    private Button _showButton;
    private TextView _status;

    private TextView _aStatus;
    private Button _aFill2;
    private Button _aFill1;
    private Button _aNoFill;
    private Button _aOther;

    private TextView _bStatus;
    private Button _bFill2;
    private Button _bFill1;
    private Button _bNoFill;
    private Button _bOther;

    private Handler _handler;

    public void OnAdLogicReady() {
        _loadSwitch.setEnabled(true);
    }

    private void LoadTracks() {
        LoadTrack(_trackA, _trackB._state);
        LoadTrack(_trackB, _trackA._state);

        int stopWaitingForFirstResponseAfter = NeftaPlugin._instance._state._firstResponseTimeoutInterstitialInMs;
        if (_isFirstRequest && stopWaitingForFirstResponseAfter > 0) {
            _isFirstRequest = false;

            _handler.postDelayed(() -> {
                if (!_isFirstResponseReceived) {
                    _isFirstResponseReceived = true;
                    LoadTracks();
                }
            }, stopWaitingForFirstResponseAfter);
        }
    }

    private void LoadTrack(Track track, State otherState) {
        if (track._state == State.Idle) {
            if (otherState == State.LoadingWithInsights || otherState == State.Shown) {
                if (_isFirstResponseReceived) {
                    LoadDefault(track);
                }
            } else {
                GetInsightsAndLoad(track);
            }
        }
    }

    private void GetInsightsAndLoad(Track request) {
        request._state = State.LoadingWithInsights;

        NeftaPlugin._instance.GetInsights(Insights.INTERSTITIAL, request._insight, (Insights insights) -> {
            Log("LoadWithInsights: " + insights);
            if (insights._interstitial != null) {
                request._insight = insights._interstitial;
                if (request._insight._floorPrice >= 0) {
                    LevelPlayInterstitialAd.Config config = new LevelPlayInterstitialAd.Config.Builder()
                            .setBidFloor(request._insight._floorPrice).build();
                    request._interstitial = new SLevelPlayInterstitialAd(request._adUnitId, config);
                } else {
                    request._interstitial = new SLevelPlayInterstitialAd(request._adUnitId);
                }
                request._interstitial.setListener(request);

                NeftaCustomAdapter.OnExternalMediationRequest(request._interstitial._i, request._insight);

                Log("Loading "+ request._adUnitId + " as Optimized with floor: " + request._insight._floorPrice);
                request._interstitial.loadAd();
            } else {
                request.OnLoadFail();
            }
        });
    }

    private void LoadDefault(Track request) {
        request._state = State.Loading;

        Log("Loading "+ request._adUnitId + " as Default");

        request._interstitial = new SLevelPlayInterstitialAd(request._adUnitId);
        request._interstitial.setListener(request);

        NeftaCustomAdapter.OnExternalMediationRequest(request._interstitial._i);

        request._interstitial.loadAd();
    }

    public InterstitialSim(Context context) {
        super(context);
        if (context instanceof Activity) {
            _activity = (Activity) context;
        }
    }

    public InterstitialSim(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        if (context instanceof Activity) {
            _activity = (Activity) context;
        }
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();

        _loadSwitch = findViewById(R.id.interstitialSim_load);
        _showButton = findViewById(R.id.interstitialSim_show);
        _status = findViewById(R.id.interstitialSim_status);

        _handler = new Handler(Looper.getMainLooper());

        _trackA = new Track("Track A");
        _trackB = new Track("Track B");

        _handler = new Handler(Looper.getMainLooper());

        _loadSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                LoadTracks();
            }
        });
        _showButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean isShown = false;
                if (_trackA._state == State.Ready) {
                    if (_trackB._state == State.Ready && _trackB._revenue > _trackA._revenue) {
                        isShown = TryShow(_trackB);
                    }
                    if (!isShown) {
                        isShown = TryShow(_trackA);
                    }
                }
                if (!isShown && _trackB._state == State.Ready) {
                    TryShow(_trackB);
                }
                UpdateShowButton();
            }
        });
        _showButton.setEnabled(false);

        _aStatus = findViewById(R.id.interstitialSim_statusA);
        _aFill2 = findViewById(R.id.interstitialSim_fill2A);
        _aFill2.setOnClickListener(v -> SimOnAdLoadedEvent(_trackA, true));
        _aFill1 = findViewById(R.id.interstitialSim_fill1A);
        _aFill1.setOnClickListener(v -> SimOnAdLoadedEvent(_trackA, false));
        _aNoFill = findViewById(R.id.interstitialSim_noFillA);
        _aNoFill.setOnClickListener(v -> SimOnAdFailedEvent(_trackA, 2));
        _aOther = findViewById(R.id.interstitialSim_OtherA);
        _aOther.setOnClickListener(v -> SimOnAdFailedEvent(_trackA, 0));
        ToggleTrackA(false, true);

        _bStatus = findViewById(R.id.interstitialSim_statusB);
        _bFill2 = findViewById(R.id.interstitialSim_fill2B);
        _bFill2.setOnClickListener(v -> SimOnAdLoadedEvent(_trackB, true));
        _bFill1 = findViewById(R.id.interstitialSim_fill1B);
        _bFill1.setOnClickListener(v -> SimOnAdLoadedEvent(_trackB, false));
        _bNoFill = findViewById(R.id.interstitialSim_noFillB);
        _bNoFill.setOnClickListener(v -> SimOnAdFailedEvent(_trackB, 2));
        _bOther = findViewById(R.id.interstitialSim_OtherB);
        _bOther.setOnClickListener(v -> SimOnAdFailedEvent(_trackB, 0));
        ToggleTrackB(false, true);
    }

    private boolean TryShow(Track request) {
        request._revenue = -1;
        if (request._interstitial.isAdReady()) {
            request._state = State.Shown;
            request._interstitial.showAd(_activity);
            return true;
        }
        request._state = State.Idle;
        RetryLoadTracks();
        return false;
    }

    public void RetryLoadTracks() {
        if (_loadSwitch.isChecked()) {
            LoadTracks();
        }
    }

    public void OnTrackLoad(boolean success) {
        if (success) {
            UpdateShowButton();
        }

        _isFirstResponseReceived = true;
        RetryLoadTracks();
    }

    private void UpdateShowButton() {
        _showButton.setEnabled(_trackA._state == State.Ready || _trackB._state == State.Ready);
    }

    private void Log(String log) {
        _status.setText(log);
        Log.i("NeftaPluginIS", "Interstitial " + log);
    }

    private class SLevelPlayInterstitialAd {
        public String _adUnitId;
        public LevelPlayInterstitialAd _i;
        public LevelPlayAdInfo _adInfo;
        public double _floor = -1;
        public LevelPlayInterstitialAdListener _listener;
        public LevelPlayImpressionData _impressionData;

        public SLevelPlayInterstitialAd(String adUnitId) {
            this(adUnitId, null);
        }

        public SLevelPlayInterstitialAd(String adUnitId, LevelPlayInterstitialAd.Config config) {
            _adUnitId = adUnitId;

            _i = new LevelPlayInterstitialAd(adUnitId);

            if (config != null) {
                _floor = config.getBidFloor();
            }
        }

        public void setListener(LevelPlayInterstitialAdListener listener) {
            _listener = listener;
        }

        public void loadAd() {
            String status = _adUnitId + " loading " + (_floor >= 0 ? " as Optimized" : "as Default");

            if (_trackA._adUnitId.equals(_adUnitId)) {
                ToggleTrackA(true, true);
                _aStatus.setText(status);
            } else {
                ToggleTrackB(true, true);
                _bStatus.setText(status);
            }
        }

        public void showAd(Activity activity) {
            NeftaCustomAdapter.OnExternalMediationImpression(_impressionData);

            NDebug.Open("Interstitial",
                    activity,
                    new Callback() {
                        @Override
                        public void onShow() {
                            _listener.onAdDisplayed(_adInfo);
                        }

                        @Override
                        public void onClick() {
                            _listener.onAdClicked(_adInfo);
                        }

                        @Override
                        public void onReward() {

                        }

                        @Override
                        public void onClose() {
                            _listener.onAdClosed(_adInfo);
                            _adInfo = null;
                        }
                    }
            );

            if (_trackA._adUnitId.equals(_adUnitId)) {
                _aStatus.setText("Showing A");
            } else {
                _bStatus.setText("Showing B");
            }
        }

        public void SimLoad(LevelPlayAdInfo ad) {
            _adInfo = ad;
            _listener.onAdLoaded(_adInfo);
        }

        public void SimFailLoad(LevelPlayAdError error) {
            _listener.onAdLoadFailed(error);
        }

        public boolean isAdReady() {
            return _adInfo != null;
        }
    }

    private void ToggleTrackA(boolean on, boolean refresh) {
        _aFill2.setEnabled(on);
        _aFill1.setEnabled(on);
        _aNoFill.setEnabled(on);
        _aOther.setEnabled(on);

        if (refresh) {
            _aFill2.setBackgroundResource(R.drawable.button);
            _aFill1.setBackgroundResource(R.drawable.button);
            _aNoFill.setBackgroundResource(R.drawable.button);
            _aOther.setBackgroundResource(R.drawable.button);
        }

        _aFill2.refreshDrawableState();
        _aFill1.refreshDrawableState();
        _aNoFill.refreshDrawableState();
        _aOther.refreshDrawableState();
    }

    private void ToggleTrackB(boolean on, boolean refresh) {
        _bFill2.setEnabled(on);
        _bFill1.setEnabled(on);
        _bNoFill.setEnabled(on);
        _bOther.setEnabled(on);

        if (refresh) {
            _bFill2.setBackgroundResource(R.drawable.button);
            _bFill1.setBackgroundResource(R.drawable.button);
            _bNoFill.setBackgroundResource(R.drawable.button);
            _bOther.setBackgroundResource(R.drawable.button);
        }

        _bFill2.refreshDrawableState();
        _bFill1.refreshDrawableState();
        _bNoFill.refreshDrawableState();
        _bOther.refreshDrawableState();
    }

    private void SimOnAdLoadedEvent(Track request, boolean isHigh) {
        double revenue = isHigh ? 0.002 : 0.001;
        if (request._interstitial._adInfo != null) {
            request._interstitial._adInfo = null;

            if (request == _trackA) {
                if (isHigh) {
                    _aFill2.setBackgroundResource(R.drawable.button);
                    _aFill2.setEnabled(false);
                } else {
                    _aFill1.setBackgroundResource(R.drawable.button);
                    _aFill1.setEnabled(false);
                }
            } else {
                if (isHigh) {
                    _bFill2.setBackgroundResource(R.drawable.button);
                    _bFill2.setEnabled(false);
                } else {
                    _bFill1.setBackgroundResource(R.drawable.button);
                    _bFill1.setEnabled(false);
                }
            }
            return;
        }

        String auctionId = java.util.UUID.randomUUID().toString();
        String adFormat = "interstitial";
        String precision = "BID";
        JSONObject impressionData = new JSONObject();
        try {
            impressionData.put("auctionId", auctionId);
            impressionData.put("adNetwork", "simulator network");
            impressionData.put("mediationAdUnitId", request._adUnitId);
            impressionData.put("mediationAdUnitName", "");
            impressionData.put("adFormat", adFormat);
            impressionData.put("instanceName", "");
            impressionData.put("instanceId", "");
            impressionData.put("country", "");
            impressionData.put("placement", "");
            impressionData.put("revenue", revenue);
            impressionData.put("precision", precision);
            impressionData.put("creativeId", "simulator creative "+ auctionId);
        } catch (JSONException e) {

        }
        LevelPlayAdInfo adInfo = new LevelPlayAdInfo(
                request._interstitial._i.getAdId(),
                request._adUnitId,
                adFormat,
                new ImpressionData(impressionData),
                new em(revenue, precision),
                new LevelPlayAdSize(10, 10, null, false, null),
                "placement name");


        request._interstitial._impressionData = new LevelPlayImpressionData(impressionData);

        if (request == _trackA) {
            ToggleTrackA(false, false);
            if (isHigh) {
                _aFill2.setBackgroundResource(R.drawable.button_fill);
                _aFill2.setEnabled(true);
            } else {
                _aFill1.setBackgroundResource(R.drawable.button_fill);
                _aFill1.setEnabled(true);
            }
            _aStatus.setText(request._adUnitId + " loaded " + revenue);
        } else {
            ToggleTrackB(false, false);
            if (isHigh) {
                _bFill2.setBackgroundResource(R.drawable.button_fill);
                _bFill2.setEnabled(true);
            } else {
                _bFill1.setBackgroundResource(R.drawable.button_fill);
                _bFill1.setEnabled(true);
            }
            _bStatus.setText(request._adUnitId + " loaded " + revenue);
        }

        request._interstitial.SimLoad(adInfo);
    }

    private void SimOnAdFailedEvent(Track request, int status) {
        if (request == _trackA) {
            if (status == 2) {
                _aNoFill.setBackgroundResource(R.drawable.button_no);
            } else {
                _aOther.setBackgroundResource(R.drawable.button_no);
            }
            ToggleTrackA(false, false);
            _aStatus.setText(request._adUnitId + " failed");
        } else {
            if (status == 2) {
                _bNoFill.setBackgroundResource(R.drawable.button_no);
            } else {
                _bOther.setBackgroundResource(R.drawable.button_no);
            }
            _bStatus.setText(request._adUnitId + " failed");
            ToggleTrackB(false, false);
        }

        int errorCode = status == 2 ? 509 : 0;
        LevelPlayAdError error = new LevelPlayAdError(request._interstitial._i.getAdId(), request._adUnitId, errorCode, "error");
        request._interstitial.SimFailLoad(error);
    }
}
