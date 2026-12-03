package com.nefta.is;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.nefta.debug.DebugServer;
import com.nefta.sdk.InitConfiguration;
import com.nefta.sdk.NeftaPlugin;
import com.ironsource.adapters.custom.nefta.NeftaCustomAdapter;
import com.unity3d.mediation.LevelPlay;
import com.unity3d.mediation.LevelPlayConfiguration;
import com.unity3d.mediation.LevelPlayInitError;
import com.unity3d.mediation.LevelPlayInitListener;
import com.unity3d.mediation.LevelPlayInitRequest;
import com.unity3d.mediation.impression.LevelPlayImpressionData;
import com.unity3d.mediation.impression.LevelPlayImpressionDataListener;

public class MainActivity extends AppCompatActivity implements LevelPlayImpressionDataListener {
    private final String TAG = "NeftaPluginIS";

    private enum TestGroup {
        Control,
        Optimized,
        NeftaDecides,
        Simulator
    }

    private InterstitialUi _interstitialUi;
    private RewardedUi _rewardedUi;
    private InterstitialSim _interstitialSim;
    private RewardedSim _rewardedSim;

    private boolean _isLevelPlayReady;
    private boolean _isNeftaReady;
    private InitConfiguration _neftaConfig;
    private boolean _groupChosen;
    private boolean _adLogicStarted;
    private TestGroup _testGroup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate( savedInstanceState );
        setContentView( R.layout.activity_main );

        InitUI();
        DebugServer.Init(this, getIntent());

        NeftaPlugin.EnableLogging(true);
        NeftaCustomAdapter.InitWithAppId(MainActivity.this, "5657497763315712", true, (InitConfiguration config) -> {
            Log.i(TAG, "Nefta initialized nuid: " + config._nuid);
            _neftaConfig = config;
            _isNeftaReady = true;

            if (_groupChosen && _testGroup == TestGroup.NeftaDecides) {
                StartAdLogic(config._isSessionOptimized);
            }
            OnAdLogicReady();
        });

        LevelPlay.setMetaData("is_test_suite", "enable");
        LevelPlay.setMetaData("is_deviceid_optout","false");
        LevelPlay.setMetaData("is_child_directed","false");
        LevelPlayInitRequest initRequest = new LevelPlayInitRequest.Builder(BuildConfig.IS_ID)
                .build();
        LevelPlayInitListener initListener = new LevelPlayInitListener() {
            @Override
            public void onInitFailed(@NonNull LevelPlayInitError error) {
                Log.i(TAG, "OnInitFailed "+ error);
            }
            @Override
            public void onInitSuccess(LevelPlayConfiguration configuration) {
                Log.i(TAG, "OnInitSuccess "+ configuration);
                _isLevelPlayReady = true;
                OnAdLogicReady();
            }
        };
        LevelPlay.addImpressionDataListener(this);
        LevelPlay.init(this, initRequest, initListener);
    }

    @Override
    public void onImpressionSuccess(@NonNull LevelPlayImpressionData levelPlayImpressionData) {
        Log.i(TAG, "onImpressionSuccess");
    }

    private void OnAdLogicReady() {
        if (_isLevelPlayReady & _isNeftaReady) {
            _interstitialUi.OnAdLogicReady();
            _rewardedUi.OnAdLogicReady();

            _interstitialSim.OnAdLogicReady();
            _rewardedSim.OnAdLogicReady();
        }
    }

    private void InitUI() {
        TextView title = findViewById(R.id.title);
        title.setText("LevelPlay Integration "+ LevelPlay.getSdkVersion());

        findViewById(R.id.testSuite).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LevelPlay.launchTestSuite(MainActivity.this);
            }
        });

        findViewById(R.id.control).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ChooseGroup(TestGroup.Control);
            }
        });
        findViewById(R.id.optimized).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ChooseGroup(TestGroup.Optimized);
            }
        });
        findViewById(R.id.indifferent).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ChooseGroup(TestGroup.NeftaDecides);
            }
        });
        findViewById(R.id.simulator).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ChooseGroup(TestGroup.Simulator);
            }
        });

        _interstitialUi = findViewById(R.id.interstitial);
        _rewardedUi = findViewById(R.id.rewarded);

        _interstitialSim = findViewById(R.id.interstitialSim);
        _rewardedSim = findViewById(R.id.rewardedSim);
    }

    private void ChooseGroup(TestGroup testGroup) {
        findViewById(R.id.groupView).setVisibility(View.GONE);
        _groupChosen = true;
        _testGroup = testGroup;

        if (testGroup == TestGroup.Simulator) {
            NeftaPlugin.SetInterstitialLogic(true);
            NeftaPlugin.SetRewardedLogic(true);
            _interstitialSim.setVisibility(View.VISIBLE);
            _rewardedSim.setVisibility(View.VISIBLE);

            _isLevelPlayReady = true;
            OnAdLogicReady();
            return;
        }
        if (testGroup == TestGroup.Control) {
            StartAdLogic(false);
        } else if (testGroup == TestGroup.Optimized) {
            StartAdLogic(true);
        } else if (testGroup == TestGroup.NeftaDecides && _isNeftaReady) {
            StartAdLogic(_neftaConfig._isSessionOptimized);
        }
    }

    private void StartAdLogic(boolean isOptimized) {
        if (_adLogicStarted) {
            return;
        }
        _adLogicStarted = true;

        Log.i(TAG, "Starting LevelPlay as " + (isOptimized ? "optimized" : "control"));
        NeftaPlugin.SetInterstitialLogic(isOptimized);
        NeftaPlugin.SetRewardedLogic(isOptimized);
        if (isOptimized) {
            _interstitialUi.Init(new InterstitialOptimized());
            _rewardedUi.Init(new RewardedOptimized());
        } else {
            _interstitialUi.Init(new InterstitialDefault());
            _rewardedUi.Init(new RewardedDefault());
        }
    }
}
