package optimize.backend;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsMdu;
import backend.mips.assembly.fake.MarsLi;
import backend.mips.assembly.fake.MarsMove;


public class DivMulStrengthReduce {
    // 常量乘、除、取模强度削弱
    private static class MagicSigned {
        final int multiplier, shift;
        final boolean needAdd;
        MagicSigned(int multiplier, int shift, boolean needAdd) {
            this.multiplier = multiplier; this.shift = shift; this.needAdd = needAdd;
        }
    }

    /*
    Part1:常量乘法强度削弱（±2^k、2^k±1、2^a±2^b）
     */
    public static void emitMulConst(Register dst, Register src, int c, Register scratch1, Register scratch2) {
        if (c == 0) {
            new MarsMove(dst, Register.ZERO);
            return;
        }
             
        if (c == 1) {
            if (dst != src)
                new MarsMove(dst, src);
            return;
        }
        
        if (c == -1) {
            new MipsAlu(MipsAlu.AluType.SUBU, dst, Register.ZERO, src);
            return;
        }
        
        if (c > 0 && (c & (c - 1)) == 0) {
            new MipsAlu(MipsAlu.AluType.SLL, dst, src, Integer.numberOfTrailingZeros(c));
            return;
        }

        if (c < 0 && c != Integer.MIN_VALUE && ((-c) & (-c - 1)) == 0) {
            new MipsAlu(MipsAlu.AluType.SLL, scratch1, src, Integer.numberOfTrailingZeros(-c));
            new MipsAlu(MipsAlu.AluType.SUBU, dst, Register.ZERO, scratch1);
            return;
        }

        if (c > 2 && ((c - 1) & (c - 2)) == 0) {
            new MipsAlu(MipsAlu.AluType.SLL, scratch1, src, Integer.numberOfTrailingZeros(c - 1));
            new MipsAlu(MipsAlu.AluType.ADDU, dst, scratch1, src);
            return;
        }

        if (c > 2 && ((c + 1) & c) == 0) {
            new MipsAlu(MipsAlu.AluType.SLL, scratch1, src, Integer.numberOfTrailingZeros(c + 1));
            new MipsAlu(MipsAlu.AluType.SUBU, dst, scratch1, src);
            return;
        }

        if (c > 0 && Integer.bitCount(c) == 2) {
            int low = Integer.numberOfTrailingZeros(c);
            int high = Integer.numberOfTrailingZeros(c ^ (1 << low));
            new MipsAlu(MipsAlu.AluType.SLL, scratch1, src, high);
            new MipsAlu(MipsAlu.AluType.SLL, scratch2, src, low);
            new MipsAlu(MipsAlu.AluType.ADDU, dst, scratch1, scratch2);
            return;
        }

        if (c > 0) {
            int low = Integer.numberOfTrailingZeros(c), shifted = c >>> low;
            if (((shifted + 1) & shifted) == 0) {
                int high = low + Integer.numberOfTrailingZeros(shifted + 1);
                if (high < 31) {
                    new MipsAlu(MipsAlu.AluType.SLL, scratch1, src, high);
                    new MipsAlu(MipsAlu.AluType.SLL, scratch2, src, low);
                    new MipsAlu(MipsAlu.AluType.SUBU, dst, scratch1, scratch2);
                    return;
                }
            }
        }
        new MarsLi(scratch1, c);
        new MipsAlu(MipsAlu.AluType.MUL, dst, src, scratch1);
    }

    /*
    Part2:有符号常量除法
     */
    public static void emitSignedDivConst(Register dst, Register src, int d, boolean nonNegative, Register scratch1, Register scratch2) {
        if (d == 1) {
            if (dst != src)
                new MarsMove(dst, src);
            return;
        }
        
        if (d == -1) {
            new MipsAlu(MipsAlu.AluType.SUBU, dst, Register.ZERO, src);
            return;
        }
        
        if (d == Integer.MIN_VALUE) {
            new MarsLi(scratch1, Integer.MIN_VALUE);
            new MipsAlu(MipsAlu.AluType.XOR, scratch1, src, scratch1);
            new MipsAlu(MipsAlu.AluType.SLTIU, dst, scratch1, 1);
            return;
        }

        boolean negDivisor = d < 0;
        int absD = negDivisor ? -d : d;

        if ((absD & (absD - 1)) == 0) {
            int k = Integer.numberOfTrailingZeros(absD);
            Register qReg = negDivisor ? scratch1 : dst;
            if (nonNegative) {
                new MipsAlu(MipsAlu.AluType.SRA, qReg, src, k);
            } else if (k == 1) {
                new MipsAlu(MipsAlu.AluType.SRL, scratch2, src, 31);
                new MipsAlu(MipsAlu.AluType.ADDU, scratch2, src, scratch2);
                new MipsAlu(MipsAlu.AluType.SRA, qReg, scratch2, 1);
            } else {
                new MipsAlu(MipsAlu.AluType.SRA, scratch2, src, 31);
                new MipsAlu(MipsAlu.AluType.SRL, scratch2, scratch2, 32 - k);
                new MipsAlu(MipsAlu.AluType.ADDU, scratch2, src, scratch2);
                new MipsAlu(MipsAlu.AluType.SRA, qReg, scratch2, k);
            }
            if (negDivisor) new MipsAlu(MipsAlu.AluType.SUBU, dst, Register.ZERO, qReg);
            return;
        }

        MagicSigned magic = computeSignedMagic(absD);
        new MarsLi(scratch1, magic.multiplier);
        new MipsMdu(MipsMdu.MduType.MULT, src, scratch1);
        new MipsMdu(MipsMdu.MduType.MFHI, scratch1);
        if (magic.needAdd) new MipsAlu(MipsAlu.AluType.ADDU, scratch1, scratch1, src);
        if (magic.shift > 0) new MipsAlu(MipsAlu.AluType.SRA, scratch1, scratch1, magic.shift);
        if (!nonNegative) {
            new MipsAlu(MipsAlu.AluType.SRL, scratch2, src, 31);
            if (negDivisor) {
                new MipsAlu(MipsAlu.AluType.ADDU, scratch1, scratch1, scratch2);
                new MipsAlu(MipsAlu.AluType.SUBU, dst, Register.ZERO, scratch1);
            } else {
                new MipsAlu(MipsAlu.AluType.ADDU, dst, scratch1, scratch2);
            }
        } else if (negDivisor) {
            new MipsAlu(MipsAlu.AluType.SUBU, dst, Register.ZERO, scratch1);
        } else if (dst != scratch1) {
            new MarsMove(dst, scratch1);
        }
    }

    /*
    Part3:有符号常量取模
     */
    public static void emitSignedRemConst(Register dst, Register src, int d, boolean nonNegative,
                                          Register scratch1, Register scratch2) {
        if (d == 1 || d == -1) { new MarsMove(dst, Register.ZERO); return; }
        if (d == Integer.MIN_VALUE) {
            new MarsLi(scratch1, Integer.MIN_VALUE);
            new MipsAlu(MipsAlu.AluType.XOR, scratch2, src, scratch1);
            new MipsAlu(MipsAlu.AluType.SLTU, scratch2, Register.ZERO, scratch2);
            new MipsAlu(MipsAlu.AluType.SUBU, scratch2, Register.ZERO, scratch2);
            new MipsAlu(MipsAlu.AluType.AND, dst, src, scratch2);
            return;
        }
        int absD = d < 0 ? -d : d;

        if (nonNegative && (absD & (absD - 1)) == 0) {
            int mask = absD - 1;
            if (mask <= 65535) {
                new MipsAlu(MipsAlu.AluType.ANDI, dst, src, mask);
            } else {
                new MarsLi(scratch1, mask);
                new MipsAlu(MipsAlu.AluType.AND, dst, src, scratch1);
            }
            return;
        }

        if (dst == src || dst == scratch1) {
            Register savedSrc = Register.V0;
            if (src != savedSrc) new MarsMove(savedSrc, src);
            emitSignedDivConst(scratch1, savedSrc, absD, nonNegative, scratch1, scratch2);
            if (dst == scratch1) {
                new MarsLi(scratch2, absD);
                new MipsAlu(MipsAlu.AluType.MUL, scratch2, scratch1, scratch2);
                new MipsAlu(MipsAlu.AluType.SUBU, dst, savedSrc, scratch2);
            } else {
                new MarsMove(dst, scratch1);
                emitMulConst(scratch1, dst, absD, scratch1, scratch2);
                new MipsAlu(MipsAlu.AluType.SUBU, dst, savedSrc, scratch1);
            }
        } else {
            emitSignedDivConst(dst, src, absD, nonNegative, scratch1, scratch2);
            emitMulConst(scratch1, dst, absD, scratch1, scratch2);
            new MipsAlu(MipsAlu.AluType.SUBU, dst, src, scratch1);
        }
    }

    private static MagicSigned computeSignedMagic(int d) {
        long ad = d, two31 = 1L << 31;
        long anc = two31 - 1 - (two31 % ad);
        int p = 31;
        long q1 = two31 / anc, r1 = two31 - q1 * anc;
        long q2 = two31 / ad, r2 = two31 - q2 * ad;
        long delta;
        do {
            p++;
            q1 *= 2; r1 *= 2;
            if (r1 >= anc) { q1++; r1 -= anc; }
            q2 *= 2; r2 *= 2;
            if (r2 >= ad) { q2++; r2 -= ad; }
            delta = ad - r2;
        } while (q1 < delta || (q1 == delta && r1 == 0));

        long mag = q2 + 1;
        return new MagicSigned((int) mag, p - 32, mag >= two31);
    }
}
