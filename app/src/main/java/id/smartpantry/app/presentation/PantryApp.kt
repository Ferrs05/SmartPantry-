package id.smartpantry.app.presentation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import id.smartpantry.domain.*
import id.smartpantry.app.R
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PantryApp(vm: PantryViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val featured by vm.featured.collectAsStateWithLifecycle()
    val nav=rememberNavController()
    val route=nav.currentBackStackEntryAsState().value?.destination?.route ?: "home"
    val context=LocalContext.current
    val modelError by vm.modelError.collectAsStateWithLifecycle()
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null) { vm.processPhoto(PhotoSource.GALLERY) { PhotoLoader.load(context,uri) }; nav.navigate("result") { launchSingleTop=true } }
    }
    val openGallery: ()->Unit = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // When the camera is reopened from the result screen, replace that result instead of stacking a second one.
    var cameraFromResult by remember { mutableStateOf(false) }
    val openCamera: ()->Unit = {
        if(cameraFromResult) nav.navigate("camera") { popUpTo("result") { inclusive=true } } else nav.navigate("camera")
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
        title={Text("Izin kamera ditolak")},text={Text(Messages.CAMERA_DENIED)},
        confirmButton={TextButton(onClick={permissionDenied=false;openGallery()},modifier=Modifier.testTag("permissionGallery")) { Text("Pilih dari Galeri") }},
        dismissButton={TextButton(onClick={permissionDenied=false
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",context.packageName,null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))},modifier=Modifier.testTag("permissionSettings")) { Text("Buka pengaturan") }},
        modifier=Modifier.testTag("permissionDialog"))
    Scaffold(topBar={
        TopAppBar(title={Text(when(route) { "result"->"Bahan kamu"; "recipes"->"Pilihan resep";
            "detail"->"Resep"; "camera"->"Foto bahan"; else->"SmartPantry" },style=MaterialTheme.typography.titleLarge)},
            colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),
            navigationIcon={ if(route!="home") IconButton(onClick={nav.popBackStack()}) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack,contentDescription="Kembali")
            } },actions={ if(route!="home") IconButton(onClick={vm.reset(); nav.navigate("home") { popUpTo("home") { inclusive=true } }}) {
                Icon(Icons.Default.Home,contentDescription="Kembali ke beranda")
            } })
    }) { padding ->
        NavHost(nav,startDestination="home",modifier=Modifier.padding(padding).fillMaxSize()) {
            composable("home") { HomeScreen(state,featured,modelError,{cameraFromResult=false;camera()},
                onGallery=openGallery,
                onManual={vm.reset();nav.navigate("result")},
                onCategory={id->vm.reset();vm.toggleIngredient(id);vm.findRecipes();nav.navigate("recipes")},
                onRecipe={id->vm.reset();vm.openRecipe(id);nav.navigate("detail")}) }
            composable("camera") { CameraScreen(onPhoto={bitmap->vm.processPhoto(PhotoSource.CAMERA) { bitmap };nav.navigate("result") { popUpTo("camera") { inclusive=true } }},
                onError={vm.error(it);nav.popBackStack()}) }
            composable("result") { ResultScreen(state,vm::toggleIngredient,onSearch={vm.findRecipes();nav.navigate("recipes")},
                onRetake={ if(state.source==PhotoSource.GALLERY) openGallery() else { cameraFromResult=true;camera() } }) }
            composable("recipes") { RecipeListScreen(state,onClick={vm.openRecipe(it);nav.navigate("detail")},
                onAddIngredients={nav.navigate("result") { popUpTo("recipes") { inclusive=true } }}) }
            composable("detail") { DetailScreen(state) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun HomeScreen(state: PantryState,featured: List<Recipe>,modelError: String?,onCamera: ()->Unit,onGallery: ()->Unit,onManual: ()->Unit,onCategory: (Int)->Unit,onRecipe: (Long)->Unit) {
    val catalog=PhotoCatalog.get(LocalContext.current)
    var credits by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding=PaddingValues(horizontal=18.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(18.dp),modifier=Modifier.fillMaxSize()) {
        item { Text("Mau masak apa?",style=MaterialTheme.typography.headlineLarge) }
        if(modelError!=null) item { Text(modelError,color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("modelError")) }
        item { Box(Modifier.fillMaxWidth().height(222.dp).clip(RoundedCornerShape(22.dp)).border(1.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(22.dp))) {
            catalog.photo("ayam_asam_manis")?.let { DishPhotoImage(it,Modifier.fillMaxSize(),960) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.82f)))))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("Ada bahan apa\nhari ini?",style=MaterialTheme.typography.headlineMedium,color=Color.White)
                Button(onClick=onCamera,shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.buttonColors(containerColor=SpColors.Blue,contentColor=Color.White),
                    modifier=Modifier.heightIn(min=48.dp).testTag("cameraButton")) {
                    Icon(painterResource(R.drawable.ic_camera),null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text("Foto Bahan");Spacer(Modifier.width(24.dp));Text("→")
                }
            }
        } }
        item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick=onManual,shape=RoundedCornerShape(12.dp),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),
                modifier=Modifier.weight(1f).heightIn(min=50.dp).testTag("manualButton"),contentPadding=PaddingValues(10.dp)) {
                Icon(Icons.Default.Add,null,Modifier.size(20.dp));Spacer(Modifier.width(6.dp));Text("Pilih bahan")
            }
            OutlinedButton(onClick=onGallery,shape=RoundedCornerShape(12.dp),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),modifier=Modifier.weight(1f).heightIn(min=50.dp),contentPadding=PaddingValues(10.dp)) {
                Icon(painterResource(R.drawable.ic_photo),null,Modifier.size(20.dp));Spacer(Modifier.width(6.dp));Text("Pilih dari Galeri",maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        } }
        item { Text("Mulai dari bahan",style=MaterialTheme.typography.titleLarge) }
        item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("Ayam" to 0,"Ikan" to 8,"Telur" to 5,"Tahu" to 6,"Tempe" to 7).forEach { (name,id)->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onCategory(id) }.padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    catalog.category(name)?.let { DishPhotoImage(it,Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).border(1.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(18.dp))) }
                    Text(name,style=MaterialTheme.typography.labelMedium)
                }
            }
        } }
        if(featured.isNotEmpty()) {
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text("Coba masak ini",style=MaterialTheme.typography.titleLarge)
                Surface(color=Color(0xFFFFE5D8),shape=RoundedCornerShape(8.dp)) { Text("MENU RUMAH",Modifier.padding(horizontal=8.dp,vertical=5.dp),style=MaterialTheme.typography.labelSmall,color=Color(0xFF9B391B)) }
            } }
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                featured.forEach { recipe -> Card(onClick={onRecipe(recipe.id)},modifier=Modifier.weight(1f),shape=RoundedCornerShape(18.dp),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) {
                    catalog.recipe(recipe.id)?.let { DishPhotoImage(it,Modifier.fillMaxWidth().aspectRatio(1.3f)) }
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(recipe.category.uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary)
                        Text(recipe.title,style=MaterialTheme.typography.titleMedium,minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text("Lihat resep →",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                    }
                } }
            } }
        }
        item { TextButton(onClick={credits=true}) { Text("Kredit foto",style=MaterialTheme.typography.labelSmall) };ErrorMessage(state.error) }
    }
    if(credits) ModalBottomSheet(onDismissRequest={credits=false}) {
        LazyColumn(Modifier.fillMaxHeight(.85f),contentPadding=PaddingValues(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            item { Text("Kredit foto",style=MaterialTheme.typography.headlineMedium) }
            items(catalog.all(),key={it.key}) { PhotoCredit(it) }
        }
    }
}

@Composable private fun PhotoCredit(photo: DishPhoto) {
    val links=LocalUriHandler.current
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text("Foto hidangan: ${photo.dishName}",style=MaterialTheme.typography.labelLarge)
        Text("${photo.author} · ${photo.license}",style=MaterialTheme.typography.bodySmall)
        Text(photo.changes,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Row { TextButton(onClick={links.openUri(photo.sourceUrl)}) { Text("Sumber foto") }
            if(photo.licenseUrl.isNotBlank()) TextButton(onClick={links.openUri(photo.licenseUrl)}) { Text("Lisensi") } }
    }
}

@Composable private fun ErrorMessage(error: String?) {
    if(error!=null) Text(error,color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("errorMessage"))
}

@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
@Composable private fun ResultScreen(state: PantryState,onToggle: (Int)->Unit,onSearch: ()->Unit,onRetake: ()->Unit) {
    var showAdd by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            state.photo?.let { bitmap ->
                // Tinggi foto dibatasi agar daftar bahan dan pesan "Bahan tidak dikenali" tetap terlihat tanpa menggulir.
                Box(Modifier.align(Alignment.CenterHorizontally).heightIn(max=340.dp).aspectRatio(bitmap.width.toFloat()/bitmap.height).clip(RoundedCornerShape(24.dp))) {
                    Image(bitmap.asImageBitmap(),"Foto bahan dan hasil deteksi",modifier=Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize()) {
                        val sx=size.width/bitmap.width; val sy=size.height/bitmap.height
                        state.detections.forEach { d ->
                            val b=d.box
                            drawRect(SpColors.Blue,Offset(b.left*sx,b.top*sy),Size((b.right-b.left)*sx,(b.bottom-b.top)*sy),
                                style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                            val label="${Ingredients.names[d.classId]} ${(d.confidence*100).roundToInt()}%"
                            val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.WHITE; textSize=12.sp.toPx() }
                            val x=(b.left*sx).coerceAtMost((size.width-paint.measureText(label)-8.dp.toPx()).coerceAtLeast(0f))
                            val y=(b.top*sy).coerceIn(0f,(size.height-20.dp.toPx()).coerceAtLeast(0f))
                            drawRect(SpColors.Blue,Offset(x,y),Size(paint.measureText(label)+8.dp.toPx(),20.dp.toPx()))
                            drawContext.canvas.nativeCanvas.drawText(label,x+4.dp.toPx(),y+15.dp.toPx(),paint)
                        }
                    }
                }
            }
            if(state.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Mengenali bahan…") }
            ErrorMessage(state.error)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                Text("Bahan pilihan",style=MaterialTheme.typography.titleLarge)
                Text("${state.selected.size} bahan",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            }
            if(!state.busy && state.photo!=null && state.error==null) Text("Deteksi selesai",modifier=Modifier.testTag("scanComplete"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            if(state.noDetection && state.selected.isEmpty()) {
                // Tabel 2.3 no. 1: pesan "Bahan tidak dikenali" dengan pilihan foto ulang atau tambah manual.
                Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth().testTag("notRecognized")) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(Messages.NOT_RECOGNIZED,style=MaterialTheme.typography.titleMedium)
                        Text(Messages.NOT_RECOGNIZED_HINT,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick=onRetake,modifier=Modifier.heightIn(min=48.dp).testTag("retakePhoto")) { Text("Foto ulang") }
                            Button(onClick={showAdd=true},modifier=Modifier.heightIn(min=48.dp).testTag("addManual")) { Text("Tambah manual") }
                        }
                    }
                }
            } else if(state.selected.isEmpty()) {
                Icon(painterResource(R.drawable.ic_food),null,Modifier.size(40.dp),tint=MaterialTheme.colorScheme.primary)
                Text("Pilih bahan yang ada di dapurmu.",color=MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text("Ketuk ✕ untuk menghapus bahan yang salah.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(state.error!=null && state.source!=null)
                OutlinedButton(onClick=onRetake,modifier=Modifier.heightIn(min=48.dp).testTag("retakePhoto")) { Text("Foto ulang") }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                state.selected.sorted().forEach { id ->
                    InputChip(selected=true,onClick={onToggle(id)},label={Text(Ingredients.names[id])},
                        leadingIcon={Icon(painterResource(IngredientIcons.of(id)),null,Modifier.size(20.dp))},
                        trailingIcon={Icon(Icons.Default.Close,contentDescription="Hapus ${Ingredients.names[id]}")})
                }
            }
            if(!(state.noDetection && state.selected.isEmpty())) OutlinedButton(onClick={showAdd=true},enabled=!state.busy,modifier=Modifier.testTag("addIngredients").heightIn(min=48.dp)) {
                Icon(Icons.Default.Add,null);Spacer(Modifier.width(8.dp));Text("Tambah")
            }
        }
        Button(onClick=onSearch,enabled=state.selected.isNotEmpty() && !state.busy,modifier=Modifier.padding(horizontal=20.dp,vertical=14.dp).fillMaxWidth().heightIn(min=56.dp).testTag("searchRecipes")) { Text("Cari resep") }
    }
    // Wireframe no. 5: lembar berisi 18 ikon bahan.
    if(showAdd) ModalBottomSheet(onDismissRequest={showAdd=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxHeight(0.85f).padding(horizontal=20.dp)) {
            Text("Pilih bahan",style=MaterialTheme.typography.headlineMedium)
            Text("${state.selected.size} dari 18 bahan dipilih",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=4.dp,bottom=12.dp))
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
                                Text(Ingredients.names[id],style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                            if(chosen) Icon(Icons.Default.Check,contentDescription="Dipilih",Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp),tint=MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Button(onClick={showAdd=false},modifier=Modifier.fillMaxWidth().padding(vertical=16.dp).heightIn(min=52.dp)) { Text("Selesai") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
@Composable private fun RecipeListScreen(state: PantryState,onClick: (Long)->Unit,onAddIngredients: ()->Unit) {
    var category by rememberSaveable { mutableStateOf("Semua") }
    var query by rememberSaveable { mutableStateOf("") }
    var onlyComplete by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    // Keep the M6 order (skor, cocok, love); filters only narrow the existing results.
    val filtered=remember(state.matches,category,query,onlyComplete) {
        state.matches.filter { (category=="Semua" || it.recipe.category.equals(category,ignoreCase=true)) &&
            it.recipe.title.contains(query,ignoreCase=true) && (!onlyComplete || it.missingIds.isEmpty()) }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item { Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text("Temukan menu yang cocok",style=MaterialTheme.typography.titleLarge)
            Text("Diurutkan dari resep dengan bahan paling lengkap.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value=query,onValueChange={query=it},placeholder={Text("Cari resep")},singleLine=true,
                leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={IconButton(onClick={showFilters=true},modifier=Modifier.testTag("recipeFilters")) { Icon(Icons.Default.Settings,contentDescription="Filter resep") }},
                modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("Semua","Ayam","Ikan","Telur","Tahu","Tempe").forEach { name ->
                    FilterChip(selected=category==name,onClick={category=name},label={Text(name)},modifier=Modifier.testTag("category-$name"))
                }
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) { state.selected.sorted().forEach { id ->
                Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primaryContainer) {
                    Text(Ingredients.names[id],Modifier.padding(horizontal=12.dp,vertical=8.dp),style=MaterialTheme.typography.labelLarge)
                }
            } }
            Text("${filtered.size} resep",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            ErrorMessage(state.error)
        } }
        if(!state.busy && filtered.isEmpty() && state.error==null) item {
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Search,null,Modifier.size(40.dp),tint=MaterialTheme.colorScheme.primary)
                Text(Messages.NO_RECIPE)
                OutlinedButton(onClick=onAddIngredients,modifier=Modifier.heightIn(min=48.dp).testTag("noRecipeAdd")) {
                    Icon(Icons.Default.Add,null);Spacer(Modifier.width(8.dp));Text("Tambah bahan")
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
            Text("Filter resep",style=MaterialTheme.typography.headlineMedium)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Semua bahan terpetakan tersedia",style=MaterialTheme.typography.titleMedium);Text("Seluruh 18 kelas bahan ikut dihitung.",style=MaterialTheme.typography.bodyMedium) }
                Switch(checked=onlyComplete,onCheckedChange={onlyComplete=it},modifier=Modifier.testTag("completeFilter"))
            }
            Button(onClick={showFilters=false},modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) { Text("Tampilkan resep") }
            TextButton(onClick={category="Semua";query="";onlyComplete=false;showFilters=false},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text("Hapus filter") }
        }
    }
}

@Composable private fun RecipeCard(match: RecipeMatch,onClick: (Long)->Unit,modifier: Modifier) {
    Card(onClick={onClick(match.recipe.id)},modifier=modifier.testTag("recipe-${match.recipe.id}"),shape=RoundedCornerShape(22.dp),
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outline),
        colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(defaultElevation=2.dp)) {
        val photo=PhotoCatalog.get(LocalContext.current).recipe(match.recipe.id)
        if(photo!=null) DishPhotoImage(photo,Modifier.fillMaxWidth().aspectRatio(1.18f))
        else MainIngredientImage(match.recipe,Modifier.fillMaxWidth().aspectRatio(1.18f))
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(match.recipe.category.uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.secondary,letterSpacing=1.sp)
            Text(match.recipe.title,style=MaterialTheme.typography.titleMedium.copy(fontSize=14.sp,lineHeight=20.sp),minLines=3,maxLines=3,overflow=TextOverflow.Ellipsis)
            Text("${match.matchedIds.size} dari ${match.recipe.ingredientIds.size} bahan tersedia",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            LinearProgressIndicator(progress={match.coverage.toFloat()},color=MaterialTheme.colorScheme.primary,trackColor=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(8.dp)))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DetailScreen(state: PantryState) {
    LazyColumn(Modifier.fillMaxSize().testTag("detailList"),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
        item { if(state.busy) LinearProgressIndicator(Modifier.fillMaxWidth()); ErrorMessage(state.error) }
        val recipe=state.detail
        if(recipe!=null) {
            item { Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                val detailPhoto=PhotoCatalog.get(LocalContext.current).recipe(recipe.id)
                if(detailPhoto==null) MainIngredientImage(recipe,Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(24.dp)))
                detailPhoto?.let { photo ->
                    DishPhotoImage(photo,Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(24.dp)).border(1.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(24.dp)),960)
                    var expanded by rememberSaveable(recipe.id) { mutableStateOf(false) }
                    TextButton(onClick={expanded=!expanded},contentPadding=PaddingValues(0.dp)) { Text("Tentang foto",style=MaterialTheme.typography.labelMedium) }
                    if(expanded) { Text("Foto contoh hidangan; penyajian resep dapat berbeda.",style=MaterialTheme.typography.bodySmall);PhotoCredit(photo) }
                }
                Text(recipe.category.uppercase(),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.secondary,letterSpacing=2.sp)
                Text(recipe.title,style=MaterialTheme.typography.headlineMedium,modifier=Modifier.testTag("detailReady"))
            } }
            item { Text("Bahan terpetakan",style=MaterialTheme.typography.titleLarge)
                val owned=recipe.ingredientIds.count { it in state.selected }
                Text("$owned dari ${recipe.ingredientIds.size} bahan tersedia",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(bottom=8.dp))
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { recipe.ingredientIds.sorted().forEach { id ->
                    val has=id in state.selected
                    Surface(shape=RoundedCornerShape(12.dp),color=if(has) SpColors.AvailableContainer else SpColors.MissingContainer) {
                        Row(Modifier.padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Icon(painterResource(IngredientIcons.of(id)),null,Modifier.size(20.dp),tint=if(has) SpColors.Available else SpColors.Missing)
                            Text(Ingredients.names[id],style=MaterialTheme.typography.labelLarge,color=if(has) SpColors.Available else SpColors.Missing)
                            Text(if(has) "✓" else "✕",fontWeight=FontWeight.Bold,color=if(has) SpColors.Available else SpColors.Missing,
                                modifier=Modifier.testTag(if(has) "status-available" else "status-missing"))
                        }
                    }
                } }
            }
            item { Text("Bahan lengkap",style=MaterialTheme.typography.titleLarge)
                // Wireframe no. 9: ✓ tersedia, ✕ merah belum dimiliki, ○ cek sendiri. Warna tidak dipakai sebagai penanda tunggal.
                Text("✓ tersedia   ✕ belum dimiliki   ○ cek sendiri",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=4.dp))
            }
            items(recipe.ingredientLines) { line ->
                val status=lineStatus(line,recipe.uncheckedLines,state.selected)
                val (mark,color)=when(status) { LineStatus.AVAILABLE->"✓" to SpColors.Available; LineStatus.MISSING->"✕" to SpColors.Missing
                    LineStatus.CHECK_YOURSELF->"○" to SpColors.Unchecked }
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.Top) {
                    Text(mark,color=color,fontWeight=FontWeight.Bold,modifier=Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(line,style=MaterialTheme.typography.bodyLarge,color=if(status==LineStatus.MISSING) SpColors.Missing else MaterialTheme.colorScheme.onSurface)
                        if(status==LineStatus.CHECK_YOURSELF) Text("cek sendiri",style=MaterialTheme.typography.bodySmall,color=SpColors.Unchecked,modifier=Modifier.testTag("checkYourself"))
                        if(status==LineStatus.MISSING) Text("belum dimiliki",style=MaterialTheme.typography.bodySmall,color=SpColors.Missing)
                    }
                }
            }
            item { Text("Periksa juga bumbu dan takarannya sebelum memasak.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            item { Text("Cara memasak",style=MaterialTheme.typography.titleLarge) }
            items(recipe.steps.indices.toList()) { index ->
                Row(horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.size(34.dp)) {
                        Box(contentAlignment=Alignment.Center) { Text("${index+1}",fontWeight=FontWeight.Bold) }
                    }
                    Text(recipe.steps[index],Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
                }
            }
            item { var expanded by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick={expanded=!expanded}) { Text("Sumber resep") }
                if(expanded) SelectionContainer { Text(recipe.sourceUrl,style=MaterialTheme.typography.bodySmall) }
            }
        } else if(!state.busy && state.error==null) item { Text("Pilih resep dari daftar untuk melihat detailnya.") }
    }
}

/** Subbab 2.3.1: resep tanpa foto hidangan ditampilkan dengan ikon bahan utamanya. */
@Composable private fun MainIngredientImage(recipe: Recipe,modifier: Modifier) {
    val main=when(recipe.category.lowercase()) { "ayam"->0; "ikan"->8; "telur"->5; "tahu"->6; "tempe"->7
        else->recipe.ingredientIds.minOrNull() ?: 0 }
    Box(modifier.background(MaterialTheme.colorScheme.primaryContainer).testTag("mainIngredientIcon"),contentAlignment=Alignment.Center) {
        Icon(painterResource(IngredientIcons.of(main)),contentDescription="Bahan utama: ${Ingredients.names[main]}",
            Modifier.size(56.dp),tint=MaterialTheme.colorScheme.primary)
    }
}
