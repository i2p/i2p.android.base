package net.i2p.android.router.stats;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import androidx.annotation.NonNull;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.google.android.material.snackbar.Snackbar;
import com.androidplot.xy.BarFormatter;
import com.androidplot.xy.BarRenderer;
import com.androidplot.xy.BoundaryMode;
import com.androidplot.xy.StepMode;
import com.androidplot.xy.XYGraphWidget;
import com.androidplot.xy.XYPlot;
import com.androidplot.xy.XYSeries;

import net.i2p.android.router.I2PFragmentBase;
import net.i2p.android.router.R;
import net.i2p.android.router.service.StatSummarizer;
import net.i2p.android.router.service.SummaryListener;
import net.i2p.android.router.util.Util;

import java.text.DateFormat;
import java.text.DecimalFormat;
import java.text.FieldPosition;
import java.text.Format;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Observable;
import java.util.Observer;

public class RateGraphFragment extends I2PFragmentBase {
    // redraws a plot whenever an update is received:
    private class MyPlotUpdater implements Observer {
        public void update(Observable o, Object arg) {
            Util.d("Redrawing plot");
            _handler.post(this::redraw);
        }

        private void redraw() {
            if (_plotUpdater == this && _ratePlot != null)
                updatePlot();
        }
    }

    public static final String RATE_NAME = "rate_name";
    public static final String RATE_PERIOD = "rate_period";

    private Handler _handler;
    private SetupTask _setupTask;
    private Snackbar graphMessage;
    private int retries;
    private SummaryListener _listener;
    private XYPlot _ratePlot;
    private MyPlotUpdater _plotUpdater;
    private int _k;

    public static RateGraphFragment newInstance(String name, long period) {
        RateGraphFragment f = new RateGraphFragment();
        Bundle args = new Bundle();
        args.putString(RATE_NAME, name);
        args.putLong(RATE_PERIOD, period);
        f.setArguments(args);
        return f;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        _handler = new Handler();
        _setupTask = new SetupTask();
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        try {
            // Avoid AndroidPlot's reflective XML configurator in minified builds.
            XYPlot plot = new XYPlot(inflater.getContext(), "");
            float dp = getResources().getDisplayMetrics().density;
            plot.getGraph().setMargins(20 * dp, 11 * dp, 10 * dp, 20 * dp);
            _ratePlot = plot;
            return plot;
        } catch (RuntimeException e) {
            Util.e("Could not create graph", e);
            android.widget.TextView message = new android.widget.TextView(inflater.getContext());
            message.setGravity(android.view.Gravity.CENTER);
            message.setText(R.string.graph_unavailable);
            return message;
        }
    }

    @Override
    public void onDestroyView() {
        _ratePlot = null;
        super.onDestroyView();
    }

    @Override
    public void onStart() {
        super.onStart();
        retries = 0;
        _handler.removeCallbacks(_setupTask);
        if (_ratePlot != null)
            _handler.postDelayed(_setupTask, 100);
    }

    @Override
    public void onStop() {
        dismissMessage();
        super.onStop();
        if (_listener != null && _plotUpdater != null) {
            Util.d("Removing plot updater from listener");
            _listener.removeObserver(_plotUpdater);
            _plotUpdater = null;
            _ratePlot.clear();
        }
        _handler.removeCallbacks(_setupTask);
    }

    private void dismissMessage() {
        if (graphMessage != null) {
            graphMessage.dismiss();
            graphMessage = null;
        }
    }

    private void waitForData() {
        if (retries++ < 5) {
            if (retries == 2) {
                graphMessage = Snackbar.make(_ratePlot, R.string.graph_loading, Snackbar.LENGTH_INDEFINITE);
                graphMessage.show();
            }
            _handler.postDelayed(_setupTask, 1000);
            return;
        }
        dismissMessage();
        graphMessage = Snackbar.make(_ratePlot, R.string.graphs_not_ready, Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.graph_retry, view -> {
                    if (graphMessage == null || _ratePlot == null) return;
                    dismissMessage();
                    retries = 0;
                    _handler.post(_setupTask);
                });
        graphMessage.show();
    }

    private class SetupTask implements Runnable {
        public void run() {
            String rateName = getArguments().getString(RATE_NAME);
            long period = getArguments().getLong(RATE_PERIOD);
            _k = 1000;
            if (rateName.startsWith("bw.") || rateName.contains("Size") || rateName.contains("Bps") || rateName.contains("memory"))
                _k = 1024;

            Util.d("Setting up " + rateName + "." + period);
            StatSummarizer summarizer = StatSummarizer.instance();
            _listener = summarizer == null ? null : summarizer.getListener(rateName, period);
            if (_listener == null) {
                waitForData();
                return;
            }
            dismissMessage();

            XYSeries rateSeries = _listener.getSeries();

            _plotUpdater = new MyPlotUpdater();

            _ratePlot.addSeries(rateSeries, new BarFormatter(Color.argb(200, 0, 80, 0), Color.argb(200, 0, 80, 0)));
            _ratePlot.calculateMinMaxVals();
            long maxX = _ratePlot.getBounds().getMaxX().longValue();

            Util.d("Adding plot updater to listener");
            _listener.addObserver(_plotUpdater);

            // Only one line, so hide the legend
            _ratePlot.getLegend().setVisible(false);

            BarRenderer renderer = _ratePlot.getRenderer(BarRenderer.class);
            renderer.setBarGroupWidth(BarRenderer.BarGroupWidthMode.FIXED_GAP, 0);

            _ratePlot.setDomainUpperBoundary(maxX, BoundaryMode.GROW);
            _ratePlot.setDomainStep(StepMode.INCREMENT_BY_VAL, 15 * 60 * 1000);
            _ratePlot.setLinesPerDomainLabel(4);

            _ratePlot.setRangeLowerBoundary(0, BoundaryMode.FIXED);
            _ratePlot.setLinesPerRangeLabel(5);

            _ratePlot.getGraph().getLineLabelStyle(XYGraphWidget.Edge.BOTTOM).setFormat(new Format() {
                private DateFormat dateFormat = SimpleDateFormat.getTimeInstance(DateFormat.SHORT);

                @Override
                public StringBuffer format(Object obj, @NonNull StringBuffer toAppendTo,
                                           @NonNull FieldPosition pos) {
                    long when = ((Number) obj).longValue();
                    Date date = new Date(when);
                    return dateFormat.format(date, toAppendTo, pos);
                }

                @Override
                public Object parseObject(String s, @NonNull ParsePosition parsePosition) {
                    return null;
                }
            });

            final int finalK = _k;
            _ratePlot.getGraph().getLineLabelStyle(XYGraphWidget.Edge.LEFT).setFormat(new Format() {

                @Override
                public StringBuffer format(Object obj, @NonNull StringBuffer toAppendTo,
                                           @NonNull FieldPosition pos) {
                    double val = ((Number) obj).doubleValue();
                    double maxY = _ratePlot.getBounds().getMaxY().doubleValue();

                    if (val == 0 || maxY < finalK) {
                        return new DecimalFormat("0").format(val, toAppendTo, pos);
                    } else if (maxY < finalK * finalK) {
                        if (val < 10 * finalK)
                            return new DecimalFormat("0.0 k").format(val / (1000), toAppendTo, pos);
                        else
                            return new DecimalFormat("0 k").format(val / (1000), toAppendTo, pos);
                    } else {
                        if (val < 10 * finalK * finalK)
                            return new DecimalFormat("0.0 M").format(val / (finalK * finalK), toAppendTo, pos);
                        else
                            return new DecimalFormat("0 M").format(val / (finalK * finalK), toAppendTo, pos);
                    }
                }

                @Override
                public Object parseObject(String source, @NonNull ParsePosition pos) {
                    return null;
                }

            });

            Util.d("Redrawing plot");
            updatePlot();
        }
    }

    private void updatePlot() {
        _ratePlot.calculateMinMaxVals();
        double maxY = _ratePlot.getBounds().getMaxY().doubleValue();
        _ratePlot.setRangeStep(StepMode.INCREMENT_BY_VAL, getRangeStep(maxY, _k));

        _ratePlot.redraw();
    }

    private double getRangeStep(double maxY, int k) {
        if (maxY >= k * k)
            return getRangeStepForScale(maxY, k * k);
        else if (maxY >= k)
            return getRangeStepForScale(maxY, k);
        else
            return getRangeStepForScale(maxY, 1);
    }

    private double getRangeStepForScale(double maxY, int scale) {
        if (maxY >= 400 * scale)
            return 40 * scale;
        else if (maxY >= 200 * scale)
            return 20 * scale;
        else if (maxY >= 100 * scale)
            return 10 * scale;
        else if (maxY >= 40 * scale)
            return 4 * scale;
        else if (maxY >= 20 * scale)
            return 2 * scale;
        else if (maxY >= 10 * scale)
            return scale;
        else if (maxY >= 4 * scale)
            return 0.4 * scale;
        else if (maxY >= 2 * scale)
            return 0.2 * scale;
        else
            return 0.1 * scale;
    }
}
