package id.smartpantry.app.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import id.smartpantry.app.R
import id.smartpantry.domain.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Akar aplikasi: tema dan bahasa dari Pengaturan, lalu navigasi. */
@Composable fun SmartPantryRoot(vm: PantryViewModel, settingsStore: SettingsStore) {
    val settings by settingsStore.settings.collectAsStateWithLifecycle()
    val dark=when(settings.theme) { ThemeMode.SYSTEM->isSystemInDarkTheme(); ThemeMode.LIGHT->false; ThemeMode.DARK->true }
    val activity=LocalActivity.current as? ComponentActivity
    LaunchedEffect(dark) {
        // Ikon status bar mengikuti tema aplikasi, bukan hanya tema sistem.
        activity?.enableEdgeToEdge(
            statusBarStyle=SystemBarStyle.auto(AndroidColor.TRANSPARENT,AndroidColor.TRANSPARENT) { dark },
            navigationBarStyle=SystemBarStyle.auto(AndroidColor.argb(0xe6,0xFF,0xFF,0xFF),AndroidColor.argb(0x80,0x1b,0x1b,0x1b)) { dark })
    }
    SmartPantryTheme(dark=dark) {
        CompositionLocalProvider(LocalStrings provides UiStrings(settings.language)) {
            PantryApp(vm,settings,settingsStore)
        }
    }
}

private object Routes {
    const val SPLASH="splash"; const val HOME="home"; const val COLLECTION="collection"; const val SETTINGS="settings"
    const val CAMERA="camera"; const val RESULT="result"; const val MATCHES="recipes"; const val DETAIL="detail"; const val BROWSE_DETAIL="browseDetail"
    const val COLLECTION_PATTERN="$COLLECTION?cat={cat}&ing={ing}"
    fun collection(category: String="", ingredient: Int=-1)="$COLLECTION?cat=$category&ing=$ingredient"
    val topLevel=setOf(HOME,COLLECTION,SETTINGS)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PantryApp(vm: PantryViewModel,settings: AppSettings,settingsStore: SettingsStore) {
    val s=LocalStrings.current
    val state by vm.state.collectAsStateWithLifecycle()
    val browse by vm.browse.collectAsStateWithLifecycle()
    val featured by vm.featured.collectAsStateWithLifecycle()
    val modelError by vm.modelError.collectAsStateWithLifecycle()
    val nav=rememberNavController()
    val route=nav.currentBackStackEntryAsState().value?.destination?.route?.substringBefore('?') ?: Routes.SPLASH
    val context=LocalContext.current
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    // true saat foto berikutnya berasal dari "Tambah dari foto lain": bahannya digabung dengan pilihan yang sudah ada.
    var appendNext by rememberSaveable { mutableStateOf(false) }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val append=appendNext; appendNext=false
        if(uri!=null) { vm.processPhoto(PhotoSource.GALLERY,append) { PhotoLoader.load(context,uri) }; nav.navigate(Routes.RESULT) { launchSingleTop=true } }
    }
    val openGallery: ()->Unit = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // Kamera yang dibuka ulang dari layar hasil menggantikan hasil lama, tidak menumpuk hasil kedua.
    // Untuk "Tambah dari foto lain", layar hasil tetap di bawah kamera agar tombol kembali tidak menghilangkan hasilnya.
    var cameraFromResult by remember { mutableStateOf(false) }
    val openCamera: ()->Unit = {
        if(cameraFromResult && !appendNext) nav.navigate(Routes.CAMERA) { popUpTo(Routes.RESULT) { inclusive=true } } else nav.navigate(Routes.CAMERA)
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) openCamera() else permissionDenied=true
    }
    val camera: ()->Unit = {
        if(ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) openCamera()
        else permission.launch(Manifest.permission.CAMERA)
    }
    // Tabel 2.3 no. 2: pesan penjelasan, tawaran galeri, atau membuka pengaturan izin.
    if(permissionDenied) AlertDialog(onDismissRequest={permissionDenied=false},
        title={Text(s.cameraDeniedTitle)},text={Text(s.cameraDeniedBody)},
        confirmButton={TextButton(onClick={permissionDenied=false;openGallery()},modifier=Modifier.testTag("permissionGallery")) { Text(s.fromGallery) }},
        dismissButton={TextButton(onClick={permissionDenied=false
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",context.packageName,null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))},modifier=Modifier.testTag("permissionSettings")) { Text(s.openSettings) }},
        modifier=Modifier.testTag("permissionDialog"))
    val goHome: ()->Unit = { appendNext=false; vm.reset(); nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive=true } } }
    Scaffold(
        topBar={ if(route!=Routes.SPLASH) TopAppBar(title={Text(when(route) { Routes.RESULT->s.titleResult; Routes.MATCHES->s.titleMatches
                Routes.DETAIL,Routes.BROWSE_DETAIL->s.titleDetail; Routes.CAMERA->s.titleCamera; Routes.COLLECTION->s.titleCollection
                Routes.SETTINGS->s.navSettings; else->"SmartPantry" },style=MaterialTheme.typography.titleLarge)},
            colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),
            navigationIcon={ if(route !in Routes.topLevel) IconButton(onClick={nav.popBackStack()}) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack,contentDescription=s.back) } },
            actions={ if(route !in Routes.topLevel) IconButton(onClick=goHome) { Icon(Icons.Default.Home,contentDescription=s.backHome) } }) },
        bottomBar={ if(route in Routes.topLevel) NavigationBar(containerColor=MaterialTheme.colorScheme.surface) {
            listOf(Triple(Routes.HOME,s.navHome,Icons.Default.Home),Triple(Routes.COLLECTION,s.navCollection,Icons.Default.Search),
                Triple(Routes.SETTINGS,s.navSettings,Icons.Default.Settings)).forEach { (target,label,icon) ->
                // Setiap tab selalu membuka layarnya sendiri dari awal; beranda tidak memulihkan koleksi yang dibuka dari ubin bahan.
                NavigationBarItem(selected=route==target,onClick={ if(route!=target) nav.navigate(if(target==Routes.COLLECTION) Routes.collection() else target) {
                        popUpTo(Routes.HOME); launchSingleTop=true } },
                    icon={Icon(icon,null)},label={Text(label)},modifier=Modifier.testTag("tab-$target"))
            }
        } }
    ) { padding ->
        NavHost(nav,startDestination=Routes.SPLASH,modifier=Modifier.padding(padding).fillMaxSize()) {
            composable(Routes.SPLASH) { SplashScreen(vm) { nav.navigate(Routes.HOME) { popUpTo(Routes.SPLASH) { inclusive=true } } } }
            composable(Routes.HOME) { HomeScreen(featured,modelError,browse.recipes?.size,
                onCamera={appendNext=false;cameraFromResult=false;camera()},onGallery={appendNext=false;openGallery()},
                onManual={vm.reset();nav.navigate(Routes.RESULT)},
                onIngredient={id->nav.navigate(Routes.collection(ingredient=id))},
                onCollection={nav.navigate(Routes.collection())},
                onRecipe={id->vm.openBrowseRecipe(id);nav.navigate(Routes.BROWSE_DETAIL)}) }
            composable(Routes.COLLECTION_PATTERN,arguments=listOf(navArgument("cat") { type=NavType.StringType; defaultValue="" },
                navArgument("ing") { type=NavType.IntType; defaultValue=-1 })) { entry ->
                CollectionScreen(browse,entry.arguments?.getString("cat").orEmpty(),entry.arguments?.getInt("ing") ?: -1,
                    onRecipe={id->vm.openBrowseRecipe(id);nav.navigate(Routes.BROWSE_DETAIL)}) }
            composable(Routes.BROWSE_DETAIL) { BrowseDetailScreen(browse) }
            composable(Routes.SETTINGS) { SettingsScreen(settings,settingsStore,browse.recipes?.size) }
            composable(Routes.CAMERA) { CameraScreen(onPhoto={bitmap->
                    val append=appendNext; appendNext=false
                    vm.processPhoto(PhotoSource.CAMERA,append) { bitmap }
                    // launchSingleTop: pada mode tambah, layar hasil sudah ada tepat di bawah kamera dan dipakai ulang.
                    nav.navigate(Routes.RESULT) { popUpTo(Routes.CAMERA) { inclusive=true }; launchSingleTop=true } },
                onError={appendNext=false;vm.error(it);nav.popBackStack()}) }
            composable(Routes.RESULT) { ResultScreen(state,vm::toggleIngredient,onSearch={vm.findRecipes();nav.navigate(Routes.MATCHES)},
                onRetake={ appendNext=false; if(state.source==PhotoSource.GALLERY) openGallery() else { cameraFromResult=true;camera() } },
                onScanDetail=vm::scanDetail,
                onAddPhoto={ source -> appendNext=true; if(source==PhotoSource.GALLERY) openGallery() else camera() }) }
            composable(Routes.MATCHES) { RecipeListScreen(state,onClick={vm.openRecipe(it);nav.navigate(Routes.DETAIL)},
                onAddIngredients={nav.navigate(Routes.RESULT) { popUpTo(Routes.MATCHES) { inclusive=true } }}) }
            composable(Routes.DETAIL) { DetailScreen(state) }
        }
    }
}

/** Layar pembuka: logo SmartPantry selama basis data, resep pilihan, dan model disiapkan. */
@Composable private fun SplashScreen(vm: PantryViewModel,onReady: ()->Unit) {
    val s=LocalStrings.current
    val ready by vm.ready.collectAsStateWithLifecycle()
    val appear=remember { Animatable(0f) }
    var minimumShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appear.animateTo(1f,tween(600)); delay(900); minimumShown=true }
    LaunchedEffect(ready,minimumShown) { if(ready && minimumShown) onReady() }
    // Logo 160 dp tepat di tengah, sama dengan layar pembuka sistem Android 12+, sehingga perpindahannya mulus.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("splash"),contentAlignment=Alignment.Center) {
        AppLogo(Modifier.size(160.dp))
        Column(Modifier.align(Alignment.Center).padding(top=160.dp+56.dp).alpha(appear.value),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("SmartPantry",style=MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(6.dp))
            Text(s.tagline,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        CircularProgressIndicator(Modifier.align(Alignment.BottomCenter).padding(bottom=56.dp).size(28.dp).alpha(appear.value),strokeWidth=3.dp)
    }
}

/** Logo aplikasi: lingkaran hijau dengan mangkuk dan daun (sama dengan ikon launcher). */
@Composable fun AppLogo(modifier: Modifier=Modifier) {
    Box(modifier.clip(CircleShape).background(Color(0xFF21633F)),contentAlignment=Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher_foreground),contentDescription="SmartPantry",modifier=Modifier.fillMaxSize().scale(1.45f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun HomeScreen(featured: List<Recipe>,modelError: Boolean,recipeCount: Int?,onCamera: ()->Unit,onGallery: ()->Unit,
    onManual: ()->Unit,onIngredient: (Int)->Unit,onCollection: ()->Unit,onRecipe: (Long)->Unit) {
    val s=LocalStrings.current
    val catalog=PhotoCatalog.get(LocalContext.current)
    LazyColumn(contentPadding=PaddingValues(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(18.dp),modifier=Modifier.fillMaxSize().testTag("homeList")) {
        item { Text(s.homeTitle,style=MaterialTheme.typography.headlineLarge,modifier=Modifier.padding(horizontal=18.dp)) }
        if(modelError) item { Text(s.message(UiError.MODEL),color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(horizontal=18.dp).testTag("modelError")) }
        item { Box(Modifier.padding(horizontal=18.dp).fillMaxWidth().height(222.dp).clip(RoundedCornerShape(22.dp)).border(1.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(22.dp))) {
            catalog.photo("ayam_asam_manis")?.let { DishPhotoImage(it,Modifier.fillMaxSize(),960) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.82f)))))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(s.heroTitle,style=MaterialTheme.typography.headlineMedium,color=Color.White)
                Button(onClick=onCamera,shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.buttonColors(containerColor=SpColors.Blue,contentColor=Color.White),
                    modifier=Modifier.heightIn(min=48.dp).testTag("cameraButton")) {
                    Icon(painterResource(R.drawable.ic_camera),null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text(s.scanIngredients)
                }
            }
        } }
        item { Row(Modifier.padding(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick=onManual,shape=RoundedCornerShape(12.dp),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),
                modifier=Modifier.weight(1f).heightIn(min=50.dp).testTag("manualButton"),contentPadding=PaddingValues(10.dp)) {
                Icon(Icons.Default.Add,null,Modifier.size(20.dp));Spacer(Modifier.width(6.dp));Text(s.pickIngredients,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            OutlinedButton(onClick=onGallery,shape=RoundedCornerShape(12.dp),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),
                modifier=Modifier.weight(1f).heightIn(min=50.dp).testTag("galleryButton"),contentPadding=PaddingValues(10.dp)) {
                Icon(painterResource(R.drawable.ic_photo),null,Modifier.size(20.dp));Spacer(Modifier.width(6.dp));Text(s.fromGallery,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        } }
        item { Text(s.startFromIngredient,style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(horizontal=18.dp)) }
        item { IngredientCarousel(catalog,onIngredient) }
        item { Card(onClick=onCollection,modifier=Modifier.padding(horizontal=18.dp).fillMaxWidth().testTag("collectionCard"),shape=RoundedCornerShape(18.dp),
            colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)) {
            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primary,modifier=Modifier.size(48.dp)) {
                    Box(contentAlignment=Alignment.Center) { Icon(painterResource(R.drawable.ic_food),null,Modifier.size(26.dp),tint=MaterialTheme.colorScheme.onPrimary) }
                }
                Column(Modifier.weight(1f)) {
                    Text(s.collectionCardTitle,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(if(recipeCount!=null) s.collectionCardBody(recipeCount) else s.loadingRecipes,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        } }
        if(featured.isNotEmpty()) {
            item { Row(Modifier.padding(horizontal=18.dp).fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text(s.tryCooking,style=MaterialTheme.typography.titleLarge)
                Surface(color=Color(0xFFFFE5D8),shape=RoundedCornerShape(8.dp)) { Text(s.homeCookingBadge,Modifier.padding(horizontal=8.dp,vertical=5.dp),style=MaterialTheme.typography.labelSmall,color=Color(0xFF9B391B)) }
            } }
            item { Row(Modifier.padding(horizontal=18.dp).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                featured.forEach { recipe -> Card(onClick={onRecipe(recipe.id)},modifier=Modifier.weight(1f).testTag("featured-${recipe.id}"),shape=RoundedCornerShape(18.dp),
                    border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                    catalog.recipe(recipe.id)?.let { DishPhotoImage(it,Modifier.fillMaxWidth().aspectRatio(1.3f)) }
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(s.category(recipe.category).uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary)
                        Text(recipe.title,style=MaterialTheme.typography.titleMedium,minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text(s.viewRecipe,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                    }
                } }
            } }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

/**
 * "Mulai dari bahan": bila bahan lebih dari lima, ubin ditampilkan dalam baris geser yang berpindah otomatis
 * setiap beberapa detik. Pengguna tetap bisa menggeser manual; animasi berhenti sementara saat disentuh.
 */
@Composable private fun IngredientCarousel(catalog: PhotoCatalog,onIngredient: (Int)->Unit) {
    val s=LocalStrings.current
    val ids=Ingredients.names.indices.toList()
    if(ids.size<=5) {
        Row(Modifier.padding(horizontal=18.dp).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            ids.forEach { id -> IngredientTile(catalog,id,s.ingredient(id),Modifier.weight(1f),onIngredient) }
        }
        return
    }
    val listState=rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(listState,dragged) {
        if(dragged) return@LaunchedEffect
        while(true) {
            delay(2800)
            val next=if(listState.canScrollForward) listState.firstVisibleItemIndex+1 else 0
            listState.animateScrollToItem(next)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Sekitar 4,6 ubin terlihat sekaligus, jadi ubin berikutnya terpotong sebagai petunjuk bisa digeser.
        val tileWidth=(maxWidth-36.dp-40.dp)/4.6f
        LazyRow(state=listState,contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.testTag("ingredientCarousel")) {
            items(ids,key={it}) { id -> IngredientTile(catalog,id,s.ingredient(id),Modifier.width(tileWidth),onIngredient) }
        }
    }
}

@Composable private fun IngredientTile(catalog: PhotoCatalog,id: Int,name: String,modifier: Modifier,onClick: (Int)->Unit) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable { onClick(id) }.padding(vertical=4.dp).testTag("ingredientTile-$id"),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)) {
        val shape=RoundedCornerShape(18.dp)
        val photo=catalog.ingredient(id)
        if(photo!=null) DishPhotoImage(photo,Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).border(1.dp,MaterialTheme.colorScheme.outline,shape),240)
        else Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.primaryContainer),contentAlignment=Alignment.Center) {
            Icon(painterResource(IngredientIcons.of(id)),null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary) }
        Text(name,style=MaterialTheme.typography.labelMedium.copy(lineHeight=15.sp),minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
    }
}

/** Koleksi resep (mode jelajah): cari, saring kategori atau bahan, urutkan. Tidak menampilkan ketersediaan bahan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun CollectionScreen(browse: BrowseState,initialCategory: String,initialIngredient: Int,onRecipe: (Long)->Unit) {
    val s=LocalStrings.current
    val categories=listOf("","ayam","ikan","telur","tahu","tempe")
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable(initialCategory) { mutableStateOf(initialCategory.lowercase()) }
    var ingredient by rememberSaveable(initialIngredient) { mutableIntStateOf(initialIngredient) }
    var sortAz by rememberSaveable { mutableStateOf(false) }
    val recipes=browse.recipes
    val shown=remember(recipes,query,category,ingredient,sortAz) {
        recipes.orEmpty().filter { (category.isEmpty() || it.category.equals(category,ignoreCase=true)) &&
            (ingredient<0 || ingredient in it.ingredientIds) && it.title.contains(query.trim(),ignoreCase=true) }
            .let { list -> if(sortAz) list.sortedBy { it.title.lowercase() } else list.sortedWith(compareByDescending<Recipe> { it.loves }.thenBy { it.id }) }
    }
    LazyVerticalGrid(GridCells.Fixed(2),Modifier.fillMaxSize().testTag("collectionGrid"),contentPadding=PaddingValues(20.dp),
        horizontalArrangement=Arrangement.spacedBy(14.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item(span={ GridItemSpan(2) }) { Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(s.browseHint,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value=query,onValueChange={query=it},placeholder={Text(s.searchTitles)},singleLine=true,
                leadingIcon={Icon(Icons.Default.Search,null)},
                trailingIcon={ if(query.isNotEmpty()) IconButton(onClick={query=""}) { Icon(Icons.Default.Close,contentDescription=s.clearFilters) } },
                modifier=Modifier.fillMaxWidth().testTag("collectionSearch"),shape=RoundedCornerShape(20.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                categories.forEach { c -> FilterChip(selected=category==c,onClick={category=c},label={Text(if(c.isEmpty()) s.all else s.category(c))},
                    modifier=Modifier.testTag("collectionCategory-${c.ifEmpty { "all" }}")) }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(selected=!sortAz,onClick={sortAz=false},label={Text(s.sortPopular)})
                FilterChip(selected=sortAz,onClick={sortAz=true},label={Text(s.sortAz)})
                if(ingredient>=0) InputChip(selected=true,onClick={ingredient=-1},label={Text(s.ingredient(ingredient))},
                    leadingIcon={Icon(painterResource(IngredientIcons.of(ingredient)),null,Modifier.size(18.dp))},
                    trailingIcon={Icon(Icons.Default.Close,contentDescription=s.clearFilters,Modifier.size(18.dp))},modifier=Modifier.testTag("collectionIngredientFilter"))
            }
            if(recipes==null) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(s.loadingRecipes) }
            else Text(s.recipeCount(shown.size),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.testTag("collectionCount"))
            if(recipes!=null && shown.isEmpty()) Text(s.noSearchResult,modifier=Modifier.padding(top=8.dp))
        } }
        gridItems(shown,key={it.id}) { recipe -> BrowseRecipeCard(recipe,onRecipe) }
    }
}

@Composable private fun BrowseRecipeCard(recipe: Recipe,onClick: (Long)->Unit) {
    val s=LocalStrings.current
    Card(onClick={onClick(recipe.id)},modifier=Modifier.testTag("browseRecipe-${recipe.id}"),shape=RoundedCornerShape(20.dp),
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
        val photo=PhotoCatalog.get(LocalContext.current).recipe(recipe.id)
        if(photo!=null) DishPhotoImage(photo,Modifier.fillMaxWidth().aspectRatio(1.18f))
        else MainIngredientImage(recipe,Modifier.fillMaxWidth().aspectRatio(1.18f))
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(s.category(recipe.category).uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary,letterSpacing=1.sp)
            Text(recipe.title,style=MaterialTheme.typography.titleMedium.copy(fontSize=14.sp,lineHeight=20.sp),minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.Favorite,null,Modifier.size(14.dp),tint=MaterialTheme.colorScheme.secondary)
                Text(s.likes(recipe.loves),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Detail resep mode jelajah: bahan dan langkah apa adanya, tanpa tanda tersedia atau belum dimiliki. */
@Composable private fun BrowseDetailScreen(browse: BrowseState) {
    val s=LocalStrings.current
    LazyColumn(Modifier.fillMaxSize().testTag("browseDetailList"),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item { if(browse.busy) LinearProgressIndicator(Modifier.fillMaxWidth()); ErrorMessage(browse.error) }
        val recipe=browse.detail ?: return@LazyColumn
        item { RecipeHeader(recipe) }
        item { Text(s.ingredients,style=MaterialTheme.typography.titleLarge) }
        items(recipe.ingredientLines) { line -> Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("•",color=MaterialTheme.colorScheme.secondary,fontWeight=FontWeight.Bold);Text(line,style=MaterialTheme.typography.bodyLarge)
        } }
        recipeStepsAndSource(recipe,s)
    }
}

@Composable private fun RecipeHeader(recipe: Recipe) {
    val s=LocalStrings.current
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        val photo=PhotoCatalog.get(LocalContext.current).recipe(recipe.id)
        if(photo!=null) {
            DishPhotoImage(photo,Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(24.dp)).border(1.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(24.dp)),960)
            Text(s.samplePhoto,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        } else MainIngredientImage(recipe,Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(24.dp)))
        Text(s.category(recipe.category).uppercase(),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.secondary,letterSpacing=2.sp)
        Text(recipe.title,style=MaterialTheme.typography.headlineMedium,modifier=Modifier.testTag("detailReady"))
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Default.Favorite,null,Modifier.size(16.dp),tint=MaterialTheme.colorScheme.secondary)
            Text(s.likes(recipe.loves),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.recipeStepsAndSource(recipe: Recipe,s: UiStrings) {
    item { Text(s.checkSeasoning,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
    item { Text(s.howToCook,style=MaterialTheme.typography.titleLarge) }
    items(recipe.steps.indices.toList()) { index ->
        Row(horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.size(34.dp)) {
                Box(contentAlignment=Alignment.Center) { Text("${index+1}",fontWeight=FontWeight.Bold) }
            }
            Text(recipe.steps[index],Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
        }
    }
    item { var expanded by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick={expanded=!expanded}) { Text(s.recipeSource) }
        if(expanded) SelectionContainer { Text(recipe.sourceUrl,style=MaterialTheme.typography.bodySmall) }
    }
}

/** Pengaturan: tampilan, bahasa, dan informasi aplikasi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SettingsScreen(settings: AppSettings,store: SettingsStore,recipeCount: Int?) {
    val s=LocalStrings.current
    val context=LocalContext.current
    var credits by rememberSaveable { mutableStateOf(false) }
    val version=remember { runCatching { context.packageManager.getPackageInfo(context.packageName,0).versionName }.getOrNull() ?: "-" }
    val model=remember { runCatching {
        val config=org.json.JSONObject(context.assets.open("android_config.json").bufferedReader().use { it.readText() })
        "${config.getString("architecture")} ${config.getString("model_version")}"
    }.getOrNull() ?: "-" }
    LazyColumn(Modifier.fillMaxSize().testTag("settingsList"),contentPadding=PaddingValues(vertical=8.dp)) {
        item { SectionTitle(s.appearance) }
        listOf(ThemeMode.SYSTEM to s.followSystem,ThemeMode.LIGHT to s.light,ThemeMode.DARK to s.dark).forEach { (mode,label) ->
            item { RadioRow(label,settings.theme==mode,Modifier.testTag("theme-${mode.name}")) { store.setTheme(mode) } }
        }
        item { HorizontalDivider(Modifier.padding(vertical=8.dp)) }
        item { SectionTitle(s.languageLabel) }
        listOf(AppLanguage.ID to "Bahasa Indonesia",AppLanguage.EN to "English").forEach { (lang,label) ->
            item { RadioRow(label,settings.language==lang,Modifier.testTag("language-${lang.name}")) { store.setLanguage(lang) } }
        }
        item { Text(s.recipeLanguageNote,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,
            modifier=Modifier.padding(horizontal=20.dp,vertical=4.dp)) }
        item { HorizontalDivider(Modifier.padding(vertical=8.dp)) }
        item { SectionTitle(s.about) }
        item { Row(Modifier.padding(horizontal=20.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            AppLogo(Modifier.size(44.dp)); Column { Text("SmartPantry",style=MaterialTheme.typography.titleMedium)
                Text("${s.version} $version",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        } }
        item { InfoRow(s.detectionModel,s.detectionModelValue(model)) }
        item { InfoRow(s.recipeData,s.recipeDataValue(recipeCount ?: 0)) }
        item { InfoRow(s.privacy,s.privacyValue) }
        item { ListItem(headlineContent={Text(s.photoCredits)},supportingContent={Text(s.photoCreditsValue)},
            modifier=Modifier.clickable { credits=true }.testTag("photoCredits"),colors=ListItemDefaults.colors(containerColor=Color.Transparent)) }
    }
    if(credits) ModalBottomSheet(onDismissRequest={credits=false}) {
        val catalog=PhotoCatalog.get(context)
        LazyColumn(Modifier.fillMaxHeight(.85f),contentPadding=PaddingValues(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            item { Text(s.photoCredits,style=MaterialTheme.typography.headlineMedium) }
            items(catalog.ingredientPhotos()+catalog.all(),key={it.key}) { PhotoCredit(it) }
        }
    }
}

@Composable private fun SectionTitle(text: String) {
    Text(text,style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(horizontal=20.dp,vertical=8.dp))
}
@Composable private fun RadioRow(label: String,selected: Boolean,modifier: Modifier,onClick: ()->Unit) {
    Row(modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=52.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
        RadioButton(selected=selected,onClick=onClick); Spacer(Modifier.width(8.dp)); Text(label,style=MaterialTheme.typography.bodyLarge)
    }
}
@Composable private fun InfoRow(label: String,value: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp)) {
        Text(label,style=MaterialTheme.typography.labelLarge); Text(value,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun PhotoCredit(photo: DishPhoto) {
    val s=LocalStrings.current
    val links=LocalUriHandler.current
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(s.photoOf(photo.dishName),style=MaterialTheme.typography.labelLarge)
        Text("${photo.author} · ${photo.license}",style=MaterialTheme.typography.bodySmall)
        Row { TextButton(onClick={links.openUri(photo.sourceUrl)}) { Text(s.photoSource) }
            if(photo.licenseUrl.isNotBlank()) TextButton(onClick={links.openUri(photo.licenseUrl)}) { Text(s.license) } }
    }
}

@Composable private fun ErrorMessage(error: UiError?) {
    if(error!=null) Text(LocalStrings.current.message(error),color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("errorMessage"))
}

@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
@Composable private fun ResultScreen(state: PantryState,onToggle: (Int)->Unit,onSearch: ()->Unit,onRetake: ()->Unit,
    onScanDetail: ()->Unit,onAddPhoto: (PhotoSource)->Unit) {
    val s=LocalStrings.current
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showPhotoSources by remember { mutableStateOf(false) }
    val photoReady=state.photo!=null && !state.busy && state.error==null
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            state.photo?.let { bitmap ->
                // Tinggi foto dibatasi agar daftar bahan dan pesan "Bahan tidak dikenali" tetap terlihat tanpa menggulir.
                Box(Modifier.align(Alignment.CenterHorizontally).heightIn(max=340.dp).aspectRatio(bitmap.width.toFloat()/bitmap.height).clip(RoundedCornerShape(24.dp))) {
                    Image(bitmap.asImageBitmap(),s.photoWithDetections,modifier=Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize()) {
                        val sx=size.width/bitmap.width; val sy=size.height/bitmap.height
                        state.detections.forEach { d ->
                            val b=d.box
                            drawRect(SpColors.Blue,Offset(b.left*sx,b.top*sy),Size((b.right-b.left)*sx,(b.bottom-b.top)*sy),
                                style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                            val label="${s.ingredient(d.classId)} ${(d.confidence*100).roundToInt()}%"
                            val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.WHITE; textSize=12.sp.toPx() }
                            val x=(b.left*sx).coerceAtMost((size.width-paint.measureText(label)-8.dp.toPx()).coerceAtLeast(0f))
                            val y=(b.top*sy).coerceIn(0f,(size.height-20.dp.toPx()).coerceAtLeast(0f))
                            drawRect(SpColors.Blue,Offset(x,y),Size(paint.measureText(label)+8.dp.toPx(),20.dp.toPx()))
                            drawContext.canvas.nativeCanvas.drawText(label,x+4.dp.toPx(),y+15.dp.toPx(),paint)
                        }
                    }
                }
            }
            if(state.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(if(state.scanningDetail) s.scanningDetail else s.recognizing) }
            ErrorMessage(state.error)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                Text(s.selectedIngredients,style=MaterialTheme.typography.titleLarge)
                Text(s.itemCount(state.selected.size),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            }
            if(!state.busy && state.photo!=null && state.error==null) Text(s.detectionDone,modifier=Modifier.testTag("scanComplete"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            if(state.noDetection && state.selected.isEmpty()) {
                // Tabel 2.3 no. 1: pesan "Bahan tidak dikenali" dengan pilihan foto ulang atau tambah manual.
                Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth().testTag("notRecognized")) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(s.notRecognized,style=MaterialTheme.typography.titleMedium)
                        Text(s.notRecognizedHint,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick=onRetake,modifier=Modifier.heightIn(min=48.dp).testTag("retakePhoto")) { Text(s.retake) }
                            Button(onClick={showAdd=true},modifier=Modifier.heightIn(min=48.dp).testTag("addManual")) { Text(s.addManually) }
                        }
                    }
                }
            } else if(state.selected.isEmpty()) {
                Icon(painterResource(R.drawable.ic_food),null,Modifier.size(40.dp),tint=MaterialTheme.colorScheme.primary)
                Text(s.pickFromKitchen,color=MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text(s.tapToRemove,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(state.error!=null && state.source!=null)
                OutlinedButton(onClick=onRetake,modifier=Modifier.heightIn(min=48.dp).testTag("retakePhoto")) { Text(s.retake) }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                state.selected.sorted().forEach { id ->
                    InputChip(selected=true,onClick={onToggle(id)},label={Text(s.ingredient(id))},
                        leadingIcon={Icon(painterResource(IngredientIcons.of(id)),null,Modifier.size(20.dp))},
                        trailingIcon={Icon(Icons.Default.Close,contentDescription=s.remove(s.ingredient(id)))})
                }
            }
            val canAdd=!(state.noDetection && state.selected.isEmpty())
            val canAddPhoto=photoReady && state.selected.isNotEmpty()
            if(canAdd || canAddPhoto) FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if(canAdd) OutlinedButton(onClick={showAdd=true},enabled=!state.busy,modifier=Modifier.testTag("addIngredients").heightIn(min=48.dp)) {
                    Icon(Icons.Default.Add,null);Spacer(Modifier.width(8.dp));Text(s.add)
                }
                // Gabungkan bahan dari beberapa foto: dapur yang ramai bisa difoto per bagian.
                if(canAddPhoto) Box {
                    OutlinedButton(onClick={showPhotoSources=true},modifier=Modifier.testTag("addFromPhoto").heightIn(min=48.dp)) {
                        Icon(painterResource(R.drawable.ic_camera),null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(s.addFromPhoto)
                    }
                    DropdownMenu(showPhotoSources,onDismissRequest={showPhotoSources=false}) {
                        DropdownMenuItem(text={Text(s.camera)},leadingIcon={Icon(painterResource(R.drawable.ic_camera),null,Modifier.size(20.dp))},
                            onClick={showPhotoSources=false;onAddPhoto(PhotoSource.CAMERA)},modifier=Modifier.testTag("addFromCamera"))
                        DropdownMenuItem(text={Text(s.gallery)},leadingIcon={Icon(painterResource(R.drawable.ic_photo),null,Modifier.size(20.dp))},
                            onClick={showPhotoSources=false;onAddPhoto(PhotoSource.GALLERY)},modifier=Modifier.testTag("addFromGallery"))
                    }
                }
            }
            if(photoReady && !state.detailScanned) Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text(s.scanDetailHint,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick=onScanDetail,modifier=Modifier.heightIn(min=48.dp).testTag("scanDetail")) {
                        Icon(Icons.Default.Search,null);Spacer(Modifier.width(8.dp));Text(s.scanDetail)
                    }
                }
            }
        }
        Button(onClick=onSearch,enabled=state.selected.isNotEmpty() && !state.busy,modifier=Modifier.padding(horizontal=20.dp,vertical=14.dp).fillMaxWidth().heightIn(min=56.dp).testTag("searchRecipes")) { Text(s.findRecipes) }
    }
    // Wireframe no. 5: lembar berisi 18 ikon bahan.
    if(showAdd) ModalBottomSheet(onDismissRequest={showAdd=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxHeight(0.85f).padding(horizontal=20.dp)) {
            Text(s.pickIngredients,style=MaterialTheme.typography.headlineMedium)
            Text(s.selectedOf18(state.selected.size),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=4.dp,bottom=12.dp))
            LazyVerticalGrid(GridCells.Fixed(3),Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                gridItems(Ingredients.names.indices.toList()) { id ->
                    val chosen=id in state.selected
                    Surface(onClick={onToggle(id)},shape=RoundedCornerShape(16.dp),
                        color=if(chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border=BorderStroke(if(chosen) 2.dp else 1.dp,if(chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        modifier=Modifier.testTag("ingredient-$id")) {
                        Box {
                            Column(Modifier.fillMaxWidth().padding(vertical=12.dp,horizontal=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Icon(painterResource(IngredientIcons.of(id)),null,Modifier.size(48.dp),
                                    tint=if(chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                Text(s.ingredient(id),style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                            if(chosen) Icon(Icons.Default.Check,contentDescription=s.selected,Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp),tint=MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Button(onClick={showAdd=false},modifier=Modifier.fillMaxWidth().padding(vertical=16.dp).heightIn(min=52.dp)) { Text(s.done) }
        }
    }
}

/** Pilihan resep (mode cari dari bahan): menampilkan bahan pilihan dan kelengkapan setiap resep. */
@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
@Composable private fun RecipeListScreen(state: PantryState,onClick: (Long)->Unit,onAddIngredients: ()->Unit) {
    val s=LocalStrings.current
    var category by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var onlyComplete by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    // Urutan M6 (skor, cocok, love) dipertahankan; filter hanya mempersempit hasil.
    val filtered=remember(state.matches,category,query,onlyComplete) {
        state.matches.filter { (category.isEmpty() || it.recipe.category.equals(category,ignoreCase=true)) &&
            it.recipe.title.contains(query,ignoreCase=true) && (!onlyComplete || it.missingIds.isEmpty()) }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item { Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text(s.findMatching,style=MaterialTheme.typography.titleLarge)
            Text(s.sortedByCompleteness,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value=query,onValueChange={query=it},placeholder={Text(s.searchRecipes)},singleLine=true,
                leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={IconButton(onClick={showFilters=true},modifier=Modifier.testTag("recipeFilters")) { Icon(Icons.Default.Settings,contentDescription=s.filterRecipes) }},
                modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("","ayam","ikan","telur","tahu","tempe").forEach { c ->
                    FilterChip(selected=category==c,onClick={category=c},label={Text(if(c.isEmpty()) s.all else s.category(c))},
                        modifier=Modifier.testTag("category-${if(c.isEmpty()) "Semua" else s.category(c)}"))
                }
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) { state.selected.sorted().forEach { id ->
                Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primaryContainer) {
                    Text(s.ingredient(id),Modifier.padding(horizontal=12.dp,vertical=8.dp),style=MaterialTheme.typography.labelLarge)
                }
            } }
            Text(s.recipeCount(filtered.size),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            ErrorMessage(state.error)
        } }
        if(!state.busy && filtered.isEmpty() && state.error==null) item {
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Search,null,Modifier.size(40.dp),tint=MaterialTheme.colorScheme.primary)
                Text(s.noRecipe)
                OutlinedButton(onClick=onAddIngredients,modifier=Modifier.heightIn(min=48.dp).testTag("noRecipeAdd")) {
                    Icon(Icons.Default.Add,null);Spacer(Modifier.width(8.dp));Text(s.addIngredients)
                }
            }
        }
        items(filtered.chunked(2),key={it.first().recipe.id}) { row ->
            Row(horizontalArrangement=Arrangement.spacedBy(14.dp),modifier=Modifier.fillMaxWidth()) {
                row.forEach { match -> RecipeCard(match,onClick,Modifier.weight(1f)) }
                if(row.size==1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if(showFilters) ModalBottomSheet(onDismissRequest={showFilters=false}) {
        Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
            Text(s.filterRecipes,style=MaterialTheme.typography.headlineMedium)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(s.allMappedAvailable,style=MaterialTheme.typography.titleMedium);Text(s.all18Counted,style=MaterialTheme.typography.bodyMedium) }
                Switch(checked=onlyComplete,onCheckedChange={onlyComplete=it},modifier=Modifier.testTag("completeFilter"))
            }
            Button(onClick={showFilters=false},modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) { Text(s.showRecipes) }
            TextButton(onClick={category="";query="";onlyComplete=false;showFilters=false},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text(s.clearFilters) }
        }
    }
}

@Composable private fun RecipeCard(match: RecipeMatch,onClick: (Long)->Unit,modifier: Modifier) {
    val s=LocalStrings.current
    Card(onClick={onClick(match.recipe.id)},modifier=modifier.testTag("recipe-${match.recipe.id}"),shape=RoundedCornerShape(22.dp),
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),
        colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(defaultElevation=2.dp)) {
        val photo=PhotoCatalog.get(LocalContext.current).recipe(match.recipe.id)
        if(photo!=null) DishPhotoImage(photo,Modifier.fillMaxWidth().aspectRatio(1.18f))
        else MainIngredientImage(match.recipe,Modifier.fillMaxWidth().aspectRatio(1.18f))
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(s.category(match.recipe.category).uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary,letterSpacing=1.sp)
            Text(match.recipe.title,style=MaterialTheme.typography.titleMedium.copy(fontSize=14.sp,lineHeight=20.sp),minLines=3,maxLines=3,overflow=TextOverflow.Ellipsis)
            Text(s.availableOf(match.matchedIds.size,match.recipe.ingredientIds.size),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            LinearProgressIndicator(progress={match.coverage},color=MaterialTheme.colorScheme.primary,trackColor=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(8.dp)))
        }
    }
}

/** Detail resep mode cari dari bahan: tanda tersedia, belum dimiliki, dan cek sendiri (KF-06). */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DetailScreen(state: PantryState) {
    val s=LocalStrings.current
    LazyColumn(Modifier.fillMaxSize().testTag("detailList"),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
        item { if(state.busy) LinearProgressIndicator(Modifier.fillMaxWidth()); ErrorMessage(state.error) }
        val recipe=state.detail
        if(recipe==null) { if(!state.busy && state.error==null) item { Text(s.pickRecipeFirst) }; return@LazyColumn }
        item { RecipeHeader(recipe) }
        item { Text(s.mappedIngredients,style=MaterialTheme.typography.titleLarge)
            val owned=recipe.ingredientIds.count { it in state.selected }
            Text(s.availableOf(owned,recipe.ingredientIds.size),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(bottom=8.dp))
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { recipe.ingredientIds.sorted().forEach { id ->
                val has=id in state.selected
                Surface(shape=RoundedCornerShape(12.dp),color=if(has) SpColors.AvailableContainer else SpColors.MissingContainer) {
                    Row(Modifier.padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Icon(painterResource(IngredientIcons.of(id)),null,Modifier.size(20.dp),tint=if(has) SpColors.Available else SpColors.Missing)
                        Text(s.ingredient(id),style=MaterialTheme.typography.labelLarge,color=if(has) SpColors.Available else SpColors.Missing)
                        Text(if(has) "✓" else "✕",fontWeight=FontWeight.Bold,color=if(has) SpColors.Available else SpColors.Missing,
                            modifier=Modifier.testTag(if(has) "status-available" else "status-missing"))
                    }
                }
            } }
        }
        item { Text(s.fullIngredients,style=MaterialTheme.typography.titleLarge)
            // Wireframe no. 9: ✓ tersedia, ✕ merah belum dimiliki, ○ cek sendiri. Warna tidak dipakai sebagai penanda tunggal.
            Text(s.legend,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=4.dp))
        }
        items(recipe.ingredientLines) { line ->
            val status=lineStatus(line,recipe.uncheckedLines,state.selected)
            val (mark,color)=when(status) { LineStatus.AVAILABLE->"✓" to SpColors.Available; LineStatus.MISSING->"✕" to SpColors.Missing
                LineStatus.CHECK_YOURSELF->"○" to SpColors.Unchecked }
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.Top) {
                Text(mark,color=color,fontWeight=FontWeight.Bold,modifier=Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(line,style=MaterialTheme.typography.bodyLarge,color=if(status==LineStatus.MISSING) SpColors.Missing else MaterialTheme.colorScheme.onSurface)
                    if(status==LineStatus.CHECK_YOURSELF) Text(s.checkYourself,style=MaterialTheme.typography.bodySmall,color=SpColors.Unchecked,modifier=Modifier.testTag("checkYourself"))
                    if(status==LineStatus.MISSING) Text(s.missing,style=MaterialTheme.typography.bodySmall,color=SpColors.Missing)
                }
            }
        }
        recipeStepsAndSource(recipe,s)
    }
}

/** Subbab 2.3.1: resep tanpa foto hidangan ditampilkan dengan ikon bahan utamanya. */
@Composable private fun MainIngredientImage(recipe: Recipe,modifier: Modifier) {
    val s=LocalStrings.current
    val main=when(recipe.category.lowercase()) { "ayam"->0; "ikan"->8; "telur"->5; "tahu"->6; "tempe"->7
        else->recipe.ingredientIds.minOrNull() ?: 0 }
    Box(modifier.background(MaterialTheme.colorScheme.primaryContainer).testTag("mainIngredientIcon"),contentAlignment=Alignment.Center) {
        Icon(painterResource(IngredientIcons.of(main)),contentDescription=s.mainIngredient(s.ingredient(main)),
            Modifier.size(56.dp),tint=MaterialTheme.colorScheme.primary)
    }
}
