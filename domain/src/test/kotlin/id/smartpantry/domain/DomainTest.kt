package id.smartpantry.domain

import org.junit.Assert.*
import org.junit.Test
import kotlin.coroutines.*

class DomainTest {
    private fun <T> runImmediate(block: suspend ()->T): T {
        var result: Result<T>?=null
        block.startCoroutine(object: Continuation<T> {
            override val context=EmptyCoroutineContext
            override fun resumeWith(value: Result<T>) { result=value }
        })
        return checkNotNull(result).getOrThrow()
    }
    private fun recipe(id: Long,ids: Set<Int>,loves: Int=0)=Recipe(id,"Resep $id",listOf("bahan"),
        listOf("langkah"),"ayam",loves,"https://cookpad.com/id/resep/$id",ids,listOf("garam"))
    private fun repository(vararg values: Recipe)=object: RecipeRepository {
        override suspend fun findCandidates(ingredientIds: Set<Int>)=values.toList()
        override suspend fun getRecipe(id: Long)=values.firstOrNull { it.id==id }
        override suspend fun count()=values.size
    }
    @Test fun classesKeepModelOrder() { assertEquals(18,Ingredients.names.size);assertEquals("Ayam",Ingredients.names[0]);assertEquals("Kentang",Ingredients.names[17]) }
    @Test fun identicalBoxesHaveIouOne() { assertEquals(1f,Box(0f,0f,10f,10f).iou(Box(0f,0f,10f,10f)),.0001f) }
    @Test fun disjointBoxesHaveIouZero() { assertEquals(0f,Box(0f,0f,10f,10f).iou(Box(20f,20f,30f,30f)),0f) }
    @Test fun partialOverlapUsesUnion() { assertEquals(25f/175,Box(0f,0f,10f,10f).iou(Box(5f,5f,15f,15f)),.0001f) }
    @Test fun zeroAreaBoxIsSafe() { assertEquals(0f,Box(0f,0f,0f,0f).iou(Box(0f,0f,0f,0f)),0f) }
    @Test fun landscapeLetterboxRestoresOriginal() {
        val lb=Letterbox(1024,512,512)
        assertEquals(128,lb.padTop)
        assertEquals(Box(0f,0f,1024f,512f),lb.restore(256f,256f,512f,256f))
    }
    @Test fun portraitLetterboxRestoresOriginal() {
        val lb=Letterbox(512,1024,512)
        assertEquals(128,lb.padLeft)
        assertEquals(Box(0f,0f,512f,1024f),lb.restore(256f,256f,256f,512f))
    }
    @Test fun boxesAreClampedToImage() { assertEquals(Box(0f,0f,512f,512f),Letterbox(512,512,512).restore(256f,256f,1000f,1000f)) }
    private fun output(vararg classes: Int): FloatArray {
        val n=classes.size
        return FloatArray(22*n).also { a ->
            classes.forEachIndexed { i,c -> a[i]=.5f;a[n+i]=.5f;a[2*n+i]=100f/512;a[3*n+i]=100f/512;a[(4+c)*n+i]=.9f-i*.1f }
        }
    }
    @Test fun sameClassOverlapsAreSuppressed() { assertEquals(1,YoloDecoder(coordinateScale=512f).decode(output(0,0),2,Letterbox(512,512,512)).size) }
    @Test fun differentClassesAreNotSuppressed() { assertEquals(2,YoloDecoder(coordinateScale=512f).decode(output(0,1),2,Letterbox(512,512,512)).size) }
    @Test fun belowThresholdRemoved() { val a=output(0);a[4]=.24f;assertTrue(YoloDecoder(coordinateScale=512f).decode(a,1,Letterbox(512,512,512)).isEmpty()) }
    @Test fun nonFiniteCoordinatesRemoved() { val a=output(0);a[0]=Float.NaN;assertTrue(YoloDecoder(coordinateScale=512f).decode(a,1,Letterbox(512,512,512)).isEmpty()) }
    @Test fun outputIsChannelMajorNormalizedCoordinates() { val d=YoloDecoder(coordinateScale=512f).decode(output(17),1,Letterbox(512,512,512)).single(); assertEquals(17,d.classId);assertEquals(Box(206f,206f,306f,306f),d.box) }
    @Test fun emptyIngredientsReturnNoRecipes() { assertTrue(runImmediate { RecommendRecipes(repository(recipe(1,setOf(0))))(emptySet()) }.isEmpty()) }
    @Test fun coverageIsRecipeIngredientsDenominator() { val match=runImmediate { RecommendRecipes(repository(recipe(1,setOf(0,1,2,3,4))))(setOf(0,1,2,3,9)) }.single();assertEquals(4f/5,match.coverage,.0001f);assertEquals(setOf(4),match.missingIds) }
    @Test fun rankByCoverageThenMatchesThenLoves() {
        val values=runImmediate { RecommendRecipes(repository(recipe(1,setOf(0,5,6)),recipe(2,setOf(0)),
            recipe(3,setOf(0,5),5),recipe(4,setOf(0,5),9)))(setOf(0,5)) }
        assertEquals(listOf(4L,3L,2L,1L),values.map { it.recipe.id })
    }
    @Test fun noMinimumCoverageThreshold() {
        // Laporan (M6): resep dengan minimal satu bahan cocok tetap tampil, walau skornya rendah.
        val match=runImmediate { RecommendRecipes(repository(recipe(1,setOf(0,1,2,3,4))))(setOf(0)) }.single()
        assertEquals(1f/5,match.coverage,.0001f)
    }
    @Test fun excludeRecipesWithoutOverlapOrSupportedIngredients() {
        assertTrue(runImmediate { RecommendRecipes(repository(recipe(1,emptySet()),recipe(2,setOf(3))))(setOf(0)) }.isEmpty())
    }
    @Test fun pixelCoordinatesNeedScaleOne() {
        val a=output(3); for(k in 0 until 4) a[k]*=512f
        assertEquals(Box(206f,206f,306f,306f),YoloDecoder(coordinateScale=1f).decode(a,1,Letterbox(512,512,512)).single().box)
    }
    @Test fun squareishPhotoUsesTwoByTwoOverlappingTiles() {
        val tiles=TileGrid.plan(1600,1200)
        assertEquals(4,tiles.size)
        // Panjang potongan = 1600/1,8 dan 1200/1,8; potongan kanan dan bawah menempel ke tepi foto.
        assertEquals(Tile(0,0,889,667),tiles[0])
        assertEquals(Tile(711,533,889,667),tiles[3])
        assertTrue(tiles[0].left+tiles[0].width>tiles[1].left)
    }
    @Test fun widePhotoUsesThreeColumnsAndTallPhotoThreeRows() {
        val wide=TileGrid.plan(728,370)
        assertEquals(6,wide.size)
        assertEquals(setOf(0,224,448),wide.map { it.left }.toSet())
        assertTrue(wide.all { it.left+it.width<=728 && it.top+it.height<=370 })
        assertEquals(6,TileGrid.plan(370,728).size)
    }
    @Test fun tilesCoverWholePhoto() {
        for((w,h) in listOf(1600 to 1200,1200 to 1600,728 to 370,64 to 48,1 to 1)) {
            val tiles=TileGrid.plan(w,h)
            assertEquals(0,tiles.minOf { it.left }); assertEquals(w,tiles.maxOf { it.left+it.width })
            assertEquals(0,tiles.minOf { it.top }); assertEquals(h,tiles.maxOf { it.top+it.height })
        }
    }
    @Test fun intersectionOverSmallerIsOneForNestedBox() {
        assertEquals(1f,Box(0f,0f,100f,100f).intersectionOverSmaller(Box(10f,10f,30f,30f)),.0001f)
        assertEquals(0f,Box(0f,0f,10f,10f).intersectionOverSmaller(Box(20f,20f,30f,30f)),0f)
    }
    @Test fun mergeKeepsSmallIngredientsFoundOnlyInTiles() {
        val full=listOf(Detection(4,.9f,Box(0f,0f,50f,50f)))
        val tile=listOf(Detection(2,.4f,Box(300f,300f,320f,320f)),Detection(0,.5f,Box(100f,100f,140f,140f)))
        assertEquals(setOf(4,2,0),mergePasses(listOf(full,tile)).map { it.classId }.toSet())
    }
    @Test fun mergeDropsPartialBoxOfSameIngredientFromAnotherPass() {
        // Tomat utuh di foto penuh, dan potongan yang hanya melihat separuhnya.
        val whole=Detection(4,.8f,Box(100f,100f,200f,200f))
        val half=Detection(4,.6f,Box(150f,100f,200f,200f))
        assertEquals(listOf(whole),mergePasses(listOf(listOf(whole),listOf(half))))
    }
    @Test fun mergeKeepsHighestConfidenceDuplicate() {
        val low=Detection(5,.3f,Box(0f,0f,40f,40f)); val high=Detection(5,.7f,Box(1f,1f,41f,41f))
        assertEquals(listOf(high),mergePasses(listOf(listOf(low),listOf(high))))
    }
    @Test fun mergeKeepsNestedBoxesFromSamePass() {
        // Dalam satu pindaian, kotak bertumpuk yang lolos NMS bisa jadi dua benda berbeda.
        val big=Detection(4,.8f,Box(0f,0f,100f,100f)); val small=Detection(4,.6f,Box(10f,10f,40f,40f))
        assertEquals(2,mergePasses(listOf(listOf(big,small))).size)
    }
    @Test fun mergeNeverSuppressesAcrossClasses() {
        val tomato=Detection(4,.8f,Box(0f,0f,100f,100f)); val chili=Detection(3,.5f,Box(0f,0f,100f,100f))
        assertEquals(2,mergePasses(listOf(listOf(tomato),listOf(chili))).size)
    }
    @Test fun synonymsMapWholeWords() {
        assertEquals(setOf(1),Ingredients.idsInLine("5 siung bawang merah"))
        assertEquals(setOf(3),Ingredients.idsInLine("7 buah cabe rawit"))
        assertEquals(setOf(5),Ingredients.idsInLine("2 butir telor"))
        assertEquals(setOf(8),Ingredients.idsInLine("1 ekor ikan lele"))
        assertEquals(setOf(12),Ingredients.idsInLine("1 batang daun bawang"))
        assertTrue(Ingredients.idsInLine("1/2 bawang bombay").isEmpty())
        assertTrue(Ingredients.idsInLine("secukupnya tahun baru").isEmpty())
    }
    @Test fun lineStatusMarksAvailableMissingAndCheckYourself() {
        val unchecked=listOf("secukupnya garam")
        assertEquals(LineStatus.AVAILABLE,lineStatus("2 potong tempe",unchecked,setOf(7)))
        assertEquals(LineStatus.MISSING,lineStatus("1 ikat kangkung",unchecked,setOf(7)))
        assertEquals(LineStatus.CHECK_YOURSELF,lineStatus("secukupnya garam",unchecked,setOf(7)))
        assertEquals(LineStatus.CHECK_YOURSELF,lineStatus("2 sdm saus tiram",unchecked,setOf(7)))
    }
}
