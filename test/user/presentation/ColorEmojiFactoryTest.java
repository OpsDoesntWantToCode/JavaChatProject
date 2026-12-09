package user.presentation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import user.presentation.ColorEmojiFactory.Token;

class ColorEmojiFactoryTest {

    @Test
    void supportsAndNormalizesVariationSelector() {
        assertTrue(ColorEmojiFactory.supports("😊"));
        assertTrue(ColorEmojiFactory.supports("☕"));
        assertTrue(ColorEmojiFactory.supports("❤️"));
        assertTrue(ColorEmojiFactory.supports("✌️"));
        assertFalse(ColorEmojiFactory.supports("abc"));
    }

    @Test
    void tokenizesMixedVietnameseTextAndColorEmojis() {
        List<Token> tokens = ColorEmojiFactory.tokenize("Chào bạn 😊 uống ☕✨ nhé!");
        assertEquals(6, tokens.size());
        assertEquals(new Token("Chào bạn ", false), tokens.get(0));
        assertEquals(new Token("😊", true), tokens.get(1));
        assertEquals(new Token(" uống ", false), tokens.get(2));
        assertEquals(new Token("☕", true), tokens.get(3));
        assertEquals(new Token("✨", true), tokens.get(4));
        assertEquals(new Token(" nhé!", false), tokens.get(5));
    }

    @Test
    void tokenizesTrailingTextCleanly() {
        List<Token> tokens = ColorEmojiFactory.tokenize("OK 👍!");
        assertEquals(3, tokens.size());
        assertEquals(new Token("OK ", false), tokens.get(0));
        assertEquals(new Token("👍", true), tokens.get(1));
        assertEquals(new Token("!", false), tokens.get(2));
    }
}
