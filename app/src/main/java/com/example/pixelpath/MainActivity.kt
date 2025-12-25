package com.example.pixelpath

// mapbox
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.pixelpath.databinding.ActivityOfflineBinding
import com.mapbox.bindgen.Value
import com.mapbox.common.Cancelable
import com.mapbox.common.MapboxOptions
import com.mapbox.common.NetworkRestriction
import com.mapbox.common.OfflineSwitch
import com.mapbox.common.TileRegionLoadOptions
import com.mapbox.common.TileStore
import com.mapbox.common.TileStoreOptions
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.GlyphsRasterizationMode
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.OfflineManager
import com.mapbox.maps.StylePackLoadOptions
import com.mapbox.maps.TileStoreUsageMode
import com.mapbox.maps.TilesetDescriptorOptions
import com.mapbox.maps.mapsOptions
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createCircleAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager

class MainActivity : AppCompatActivity() {
    private val tileStore: TileStore by lazy { TileStore.create() }
    private val offlineManager: OfflineManager by lazy {
        MapboxOptions.mapsOptions.tileStore = tileStore
        MapboxOptions.mapsOptions.tileStoreUsageMode = TileStoreUsageMode.READ_ONLY
        OfflineManager().also{
            MapboxOptions.mapsOptions.tileStore = null
        }
    }
    private val offlineLogsAdapter: OfflineLogsAdapter by lazy {
        OfflineLogsAdapter()
    }
    private var mapView: MapView? = null
    private lateinit var handler: Handler
    private lateinit var binding: ActivityOfflineBinding // ActivityOfflineBinder
    private var stylePackCancelable: Cancelable? = null
    private var tilePackCancelable: Cancelable? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        binding = ActivityOfflineBinding.inflate(layoutInflater) // AOB after equals to
        setContentView(binding.root)
        handler = Handler(Looper.getMainLooper())

        // Initialize a logger that writes into the recycler view
        binding.recycler.layoutManager = LinearLayoutManager(this)
        binding.recycler.adapter = offlineLogsAdapter

        prepareDownloadButton()
    }
    private fun prepareDownloadButton() {
        updateButton("DOWNLOAD") {
            downloadOfflineRegion()
        }
    }

    private fun prepareCancelButton() {
        updateButton("CANCEL DOWNLOAD") {
            stylePackCancelable?.cancel()
            tilePackCancelable?.cancel()
            prepareDownloadButton()
        }
    }

    private fun prepareViewMapButton(){
        OfflineSwitch.getInstance().isMapboxStackConnected = false

        logInfoMessage("Mapbox network stack disabled.")
        handler.post{
            updateButton("View Map"){
                mapView = MapView(this@MainActivity).also { mapview ->
                    val mapboxMap = mapview.mapboxMap
                    mapboxMap.setCamera(CameraOptions.Builder().zoom(ZOOM).center(PU).build())
                    mapboxMap.loadStyle("mapbox://styles/rahul1805/clslx75fd000t01qq54qm0m6v"){
                        // commented-for-test-purposes -- uncomment-later
                        mapview.annotations.createCircleAnnotationManager().create(
                            CircleAnnotationOptions()
                                .withPoint(PU)
                                .withCircleColor(Color.RED)
                        )
                        //test-code-below
                        addAnnotationToMap()
                        //test-code-above
                    }
                }
                binding.container.addView(mapView)
                mapView?.onStart()
                prepareShowDownloadedRegionButton()
            }
        }
    }

    //test-code-below
    private fun addAnnotationToMap(){

        bitmapFromDrawableRes(
            this@MainActivity,
            R.drawable.red_marker
        )?.let {
//            val annotationApi = mapView?.annotations
            mapView!!.annotations.createPointAnnotationManager().create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(73.36369428786944, 22.28963226390924))
                    // .withData()
                    .withIconImage(it)
            )
            mapView!!.annotations.createPointAnnotationManager().create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(73.36241207074329, 22.2934741517483))
                    .withIconImage(it)
            )
        }
    }
    private fun bitmapFromDrawableRes(context: Context, @DrawableRes resourceId: Int) =
        convertDrawableToBitmap(AppCompatResources.getDrawable(context, resourceId))
    private fun convertDrawableToBitmap(sourceDrawable: Drawable?): Bitmap? {
        if (sourceDrawable == null) {
            return null
        }
        return if (sourceDrawable is BitmapDrawable) {
            sourceDrawable.bitmap
        } else {
            val constantState = sourceDrawable.constantState ?: return null
            val drawable = constantState.newDrawable().mutate()
            val bitmap: Bitmap = Bitmap.createBitmap(
                drawable.intrinsicWidth, drawable.intrinsicHeight,
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        }
    }
    //test-code-above
    private fun prepareShowDownloadedRegionButton(){
        updateButton("SHOW DOWNLOADED REGIONS"){
            showDownloadedRegions()
            prepareRemoveOfflineRegionButton()
        }
    }

    private fun prepareRemoveOfflineRegionButton() {
        updateButton("REMOVE DOWNLOADED REGIONS") {
            removeOfflineRegions()
            showDownloadedRegions()
            binding.container.removeAllViews()

            // Re-enable the Mapbox network stack, so that the new offline region download can succeed.
            OfflineSwitch.getInstance().isMapboxStackConnected = true
            logInfoMessage("Mapbox network stack enabled.")

            prepareDownloadButton()
        }
    }

    private fun updateButton(text: String, listener: View.OnClickListener) {
        binding.button.text = text
        binding.button.setOnClickListener(listener)
    }

    private fun downloadOfflineRegion(){
        stylePackCancelable = offlineManager.loadStylePack(
            "mapbox://styles/rahul1805/clslx75fd000t01qq54qm0m6v",
            StylePackLoadOptions.Builder()
                .glyphsRasterizationMode(GlyphsRasterizationMode.IDEOGRAPHS_RASTERIZED_LOCALLY)
                .metadata(Value(STYLE_PACK_METADATA))
                .build(),
            { progress ->
                updateStylePackDownloadProgress(
                    progress.completedResourceCount,
                    progress.requiredResourceCount,
                    "StylePackLoadProgress: $progress"
                )
            },
            { expected ->
                if(expected.isValue){
                    expected.value?.let{stylePack ->
                        logSuccessMessage("StylePack Downloaded: $stylePack")
                        if(binding.tilePackDownloadProgress.progress == binding.tilePackDownloadProgress.max){
                            prepareViewMapButton()
                        } else{
                            logInfoMessage("Waiting for tile region download to be finished.")
                        }
                    }
                }
                expected.error?.let{
                    logErrorMessage("StylePackError:  $it")
                }
            }
        )
        val tilesetDescriptor = offlineManager.createTilesetDescriptor(
            TilesetDescriptorOptions.Builder()
                .styleURI("mapbox://styles/rahul1805/clslx75fd000t01qq54qm0m6v")
                .minZoom(0)
                .maxZoom(16)
                .build()
        )
        tilePackCancelable = tileStore.loadTileRegion(
            TILE_REGION_ID,
            TileRegionLoadOptions.Builder()
                .geometry(myGeometry)
                .descriptors(listOf(tilesetDescriptor))
                .metadata(Value(TILE_REGION_METADATA))
                .acceptExpired(true)
                .networkRestriction(NetworkRestriction.NONE)
                .build(),
            { progress ->
                updateTileRegionDownloadProgress(
                    progress.completedResourceCount,
                    progress.requiredResourceCount,
                    "TileRegionLoadProgress: $progress"
                )
            }
        ) { expected ->
            if(expected.isValue){
                expected.value?.let{region ->
                    logSuccessMessage("TileRegion downloaded: $region")
                    if(binding.stylePackDownloadProgress.progress == binding.stylePackDownloadProgress.max){
                        prepareViewMapButton()
                    } else{
                        logInfoMessage("Waiting for style pack download to be finished.")
                    }
                }
            }
            expected.error?.let {
                // Handle error occurred during the tile region download.
                logErrorMessage("TileRegionError: $it")
            }
        }
        prepareCancelButton()
    }
    private fun showDownloadedRegions() {
        // Get a list of tile regions that are currently available.
        tileStore.getAllTileRegions { expected ->
            if (expected.isValue) {
                expected.value?.let { tileRegionList ->
                    logInfoMessage("Existing tile regions: $tileRegionList")
                }
            }
            expected.error?.let { tileRegionError ->
                logErrorMessage("TileRegionError: $tileRegionError")
            }
        }
        offlineManager.getAllStylePacks { expected ->
            if (expected.isValue) {
                expected.value?.let { stylePackList ->
                    logInfoMessage("Existing style packs: $stylePackList")
                }
            }
            expected.error?.let { stylePackError ->
                logErrorMessage("StylePackError: $stylePackError")
            }
        }
    }
    private fun removeOfflineRegions() {
        tileStore.removeTileRegion(TILE_REGION_ID)

        tileStore.setOption(TileStoreOptions.DISK_QUOTA, Value(0))

        offlineManager.removeStylePack("mapbox://styles/rahul1805/clslx75fd000t01qq54qm0m6v")

        MapboxMap.clearData {
            it.error?.let { error ->
                logErrorMessage(error)
            }
        }

        updateStylePackDownloadProgress(0, 0)
        updateTileRegionDownloadProgress(0, 0)
    }
    private fun updateStylePackDownloadProgress(progress: Long, max: Long, message: String? = null) {
        binding.stylePackDownloadProgress.max = max.toInt()
        binding.stylePackDownloadProgress.progress = progress.toInt()
        message?.let {
            offlineLogsAdapter.addLog(OfflineLog.StylePackProgress(it))
        }
    }

    private fun updateTileRegionDownloadProgress(progress: Long, max: Long, message: String? = null) {
        binding.tilePackDownloadProgress.max = max.toInt()
        binding.tilePackDownloadProgress.progress = progress.toInt()
        message?.let {
            offlineLogsAdapter.addLog(OfflineLog.TilePackProgress(it))
        }
    }

    private fun logInfoMessage(message: String) {
        offlineLogsAdapter.addLog(OfflineLog.Info(message))
    }

    private fun logErrorMessage(message: String) {
        offlineLogsAdapter.addLog(OfflineLog.Error(message))
    }

    private fun logSuccessMessage(message: String) {
        offlineLogsAdapter.addLog(OfflineLog.Success(message))
    }

    override fun onStart() {
        super.onStart()
        mapView?.onStart()
    }

    override fun onStop() {
        super.onStop()
        mapView?.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        stylePackCancelable?.cancel()
        tilePackCancelable?.cancel()
        removeOfflineRegions()
        OfflineSwitch.getInstance().isMapboxStackConnected = true
        mapView?.onDestroy()
    }
    private class OfflineLogsAdapter : RecyclerView.Adapter<OfflineLogsAdapter.ViewHolder>() {
        private var isUpdating: Boolean = false
        private val updateHandler = Handler(Looper.getMainLooper())
        private val logs = ArrayList<OfflineLog>()

        @SuppressLint("NotifyDataSetChanged")
        private val updateRunnable = Runnable {
            notifyDataSetChanged()
            isUpdating = false
        }

        class ViewHolder internal constructor(view: View) : RecyclerView.ViewHolder(view) {
            internal var alertMessageTv: TextView = view.findViewById(R.id.alert_message)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view =
                LayoutInflater.from(parent.context).inflate(R.layout.item_gesture_alert, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val alert = logs[position]
            holder.alertMessageTv.text = alert.message
            holder.alertMessageTv.setTextColor(
                ContextCompat.getColor(holder.alertMessageTv.context, alert.color)
            )
        }

        override fun getItemCount(): Int {
            return logs.size
        }

        fun addLog(alert: OfflineLog) {
            when (alert) {
                is OfflineLog.Error -> Log.e(TAG, alert.message)
                else -> Log.d(TAG, alert.message)
            }
            logs.add(0, alert)
            if (!isUpdating) {
                isUpdating = true
                updateHandler.postDelayed(updateRunnable, 250)
            }
        }
    }
    private sealed class OfflineLog(val message: String, val color: Int) {
        class Info(message: String) : OfflineLog(message, android.R.color.black)
        class Error(message: String) : OfflineLog(message, android.R.color.holo_red_dark)
        class Success(message: String) : OfflineLog(message, android.R.color.holo_green_dark)
        class TilePackProgress(message: String) : OfflineLog(message, android.R.color.holo_purple)
        class StylePackProgress(message: String) : OfflineLog(message, android.R.color.holo_orange_dark)
    }

    companion object {
        private const val TAG = "OfflineActivity"
        private const val ZOOM = 15.0
        private val PU: Point = Point.fromLngLat(73.364069, 22.288884) // 139.769305 and 35.682027
        private val myGeometry = Polygon.fromLngLats(listOf(
            listOf(
                Point.fromLngLat(73.35496541883259, 22.297258936094735),
                Point.fromLngLat(73.3713558391564, 22.297452427172715),
                Point.fromLngLat(73.37059774953983, 22.287753357045176),
                Point.fromLngLat(73.35608948274597,22.287197030867105),
                Point.fromLngLat(73.354991559854, 22.297258936094735)
            )
        ))
        private const val TILE_REGION_ID = "rahul1805.1diav8ur"
        private const val STYLE_PACK_METADATA = "my-outdoor-style-pack"
        private const val TILE_REGION_METADATA = "my-outdoors-tile-region"
    }
}