package id.smartpantry.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.smartpantry.data.*
import id.smartpantry.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RuntimeTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun recipeDatabaseOpensAndRanksRealRecipes()= runBlocking {
        val db=RecipeDatabase.open(context)
        try {
            val repo=LocalRecipeRepository(db.dao())
            assertEquals(7415,repo.count())
            val matches=RecommendRecipes(repo)(setOf(0,1,2,3))
            assertTrue(matches.isNotEmpty())
            assertTrue(matches.first().coverage>0)
            val recipe=repo.getRecipe(matches.first().recipe.id)!!
            assertTrue(recipe.steps.isNotEmpty())
            assertTrue(recipe.sourceUrl.startsWith("https://cookpad.com/"))
            assertEquals(recipe.ingredientIds.size,recipe.ingredientIds.toSet().size)
        } finally { db.close() }
    }
    @Test fun recommendationWithoutThresholdStaysFast()= runBlocking {
        // M6 tanpa ambang: bahan umum bisa mencocokkan ribuan resep, daftar tetap harus cepat dihitung.
        val db=RecipeDatabase.open(context)
        try {
            val repo=LocalRecipeRepository(db.dao())
            RecommendRecipes(repo)(setOf(1))  // pemanasan: salin aset database saat pertama dibuka
            val start=System.nanoTime()
            val matches=RecommendRecipes(repo)(setOf(0,1,2,3,4,5))
            val ms=(System.nanoTime()-start)/1_000_000
            android.util.Log.i("SmartPantryPerf","M6 ${matches.size} resep dalam $ms ms")
            assertTrue(matches.size>1000)
            assertTrue(matches.zipWithNext().all { (a,b) -> a.coverage>=b.coverage })
            assertTrue("M6 terlalu lambat: $ms ms",ms<2000)
        } finally { db.close() }
    }
    @Test fun bundledModelRunsOnCpuAndReturnsValidBounds()= runBlocking {
        val detector=LiteRtIngredientDetector(context)
        try {
            val result=detector.detect(RgbImage(320,240,IntArray(320*240) { 0xff000000.toInt() }))
            assertTrue(result.inferenceMs>=0)
            result.detections.forEach {
                assertTrue(it.classId in 0..17)
                assertTrue(it.confidence in .25f..1f)
                assertTrue(it.box.left>=0 && it.box.right<=320 && it.box.top>=0 && it.box.bottom<=240)
            }
        } finally { detector.close() }
    }
    /** Pindai detail memakai model asli: kotak dari setiap potongan harus kembali ke koordinat foto utuh. */
    @Test fun detailedScanKeepsBoxesInsidePhoto()= runBlocking {
        val detector=LiteRtIngredientDetector(context)
        try {
            val (w,h)=728 to 370
            val image=RgbImage(w,h,IntArray(w*h) { i -> 0xff000000.toInt() or ((i*2654435761L).toInt() and 0xffffff) })
            val single=detector.detect(image)
            val detailed=detector.detectDetailed(image)
            android.util.Log.i("SmartPantryPerf","Pindai biasa ${single.inferenceMs} ms, pindai detail ${detailed.inferenceMs} ms")
            detailed.detections.forEach {
                assertTrue(it.classId in 0..17)
                assertTrue(it.confidence in .25f..1f)
                assertTrue(it.box.left>=0 && it.box.right<=w && it.box.top>=0 && it.box.bottom<=h)
            }
        } finally { detector.close() }
    }
    @Test fun appHasNoInternetPermission() {
        val info=context.packageManager.getPackageInfo(context.packageName,android.content.pm.PackageManager.GET_PERMISSIONS)
        assertFalse(info.requestedPermissions.orEmpty().contains("android.permission.INTERNET"))
    }
}
