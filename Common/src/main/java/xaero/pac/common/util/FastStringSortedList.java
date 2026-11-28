/*
 * Open Parties and Claims - adds chunk claims and player parties to Minecraft
 * Copyright (C) 2026, Xaero <xaero1996@gmail.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of version 3 of the GNU Lesser General Public License
 * (LGPL-3.0-only) as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received copies of the GNU Lesser General Public License
 * and the GNU General Public License along with this program.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package xaero.pac.common.util;

import it.unimi.dsi.fastutil.chars.CharArrayList;
import it.unimi.dsi.fastutil.chars.CharList;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Allows storing a very large number (100000+) of alphabetically sorted values with much faster new additions at very
 * high list sizes depending on maxDepth.
 * A regular array list can still be faster for smaller list sizes (< 10000).
 * Higher maxDepth works better for larger lists, lower for smaller ones.
 */
public class FastStringSortedList<T> implements Iterable<T> {

	private final FastStringSortedList<T> parent;
	private final char keyChar;
	private final int depth;
	private final int maxDepth;
	private final CharList subListKeyChars;
	private final List<FastStringSortedList<T>> subLists;
	private List<String> valueKeys;//can have duplicates, not a unique identifier
	private List<T> values;
	private int size;
	private long modificationCount;

	public FastStringSortedList(int maxDepth) {
		this(null, ' ', 0, maxDepth);
	}

	private FastStringSortedList(FastStringSortedList<T> parent, char keyChar, int depth, int maxDepth) {
		if((depth == 0) != (parent == null))
			throw new IllegalArgumentException("Depth must be 0 for the root list and parent should be null");
		this.parent = parent;
		this.keyChar = keyChar;
		this.depth = depth;
		this.maxDepth = maxDepth;
		this.subListKeyChars = isDeepest() ? null : new CharArrayList();
		this.subLists = isDeepest() ? null : new ArrayList<>();
	}

	public int getIndex(String key){
		if(valueKeys != null && (subLists == null || key.length() == depth))
			return Collections.binarySearch(valueKeys, key);
		if(depth >= key.length())
			return -1;
		if(subLists == null || subLists.isEmpty())
			return -1;
		int baseIndex = valueKeys != null ? valueKeys.size() : 0;
		char requestedKeyChar = key.charAt(depth);
		int subListIndex = Collections.binarySearch(subListKeyChars, requestedKeyChar);
		if(subListIndex < 0){
			int wouldBeSubListIndex = -subListIndex - 1;
			int wouldBeIndex = baseIndex;
			for(int i = 0; i < wouldBeSubListIndex; i++)
				wouldBeIndex += subLists.get(i).size();
			return -wouldBeIndex - 1;
		}
		int index = baseIndex;
		for(int i = 0; i < subListIndex; i++)
			index += subLists.get(i).size();
		int subIndex = subLists.get(subListIndex).getIndex(key);
		if(subIndex < 0)
			index = -index + subIndex;
		else
			index += subIndex;
		return index;
	}

	public T get(int index){
		if(index < 0 || index >= size())
			throw new IndexOutOfBoundsException(index);
		int localValuesCount = values == null ? 0 : values.size();
		if(index < localValuesCount)
			return values.get(index);
		int subIndex = index - localValuesCount;
		for(int i = 0; i < subLists.size(); i++) {
			FastStringSortedList<T> sub = subLists.get(i);
			if(subIndex >= sub.size()) {
				subIndex -= sub.size();
				continue;
			}
			return sub.get(subIndex);
		}
		throw new IllegalStateException();
	}

	public String getKey(int index){
		if(index < 0 || index >= size())
			throw new IndexOutOfBoundsException(index);
		int localValuesCount = valueKeys == null ? 0 : valueKeys.size();
		if(index < localValuesCount)
			return valueKeys.get(index);
		int subIndex = index - localValuesCount;
		for(int i = 0; i < subLists.size(); i++) {
			FastStringSortedList<T> sub = subLists.get(i);
			if(subIndex >= sub.size()) {
				subIndex -= sub.size();
				continue;
			}
			return sub.getKey(subIndex);
		}
		throw new IllegalStateException();
	}

	public void add(String key, T value){
		if(value == null)
			throw new IllegalArgumentException("Null values are not supported!");
		if(depth > key.length())
			throw new IllegalArgumentException("The key is too short! Something went wrong.");
		if(depth > 0 && key.charAt(depth - 1) != keyChar)
			throw new IllegalArgumentException("The provided key can't possibly the suitable for this sub-list!");
		if(depth == key.length() || isDeepest()){
			if(valueKeys == null){
				valueKeys = new ArrayList<>();
				values = new ArrayList<>();
			}
			int localValueIndex = Collections.binarySearch(valueKeys, key);
			if(localValueIndex < 0)
				localValueIndex = -localValueIndex - 1;
			valueKeys.add(localValueIndex, key);
			values.add(localValueIndex, value);
			count(1);
			return;
		}
		FastStringSortedList<T> subList;
		char requestedKeyChar = key.charAt(depth);
		int subListIndex = Collections.binarySearch(subListKeyChars, requestedKeyChar);
		if(subListIndex < 0){
			int createsSubListIndex = -subListIndex - 1;
			subListKeyChars.add(createsSubListIndex, requestedKeyChar);
			subLists.add(createsSubListIndex, subList = new FastStringSortedList<>(this, requestedKeyChar, depth + 1, maxDepth));
		} else
			subList = subLists.get(subListIndex);
		subList.add(key, value);
	}

	public boolean remove(int index){
		return removeOnMatch(index, null);
	}

	private boolean removeOnMatch(int index, T value){
		if(index < 0 || index >= size())
			throw new IndexOutOfBoundsException(index);
		int localValuesCount = values == null ? 0 : values.size();
		if(index < localValuesCount) {
			T valueAtIndex = value == null ? null : values.get(index);
			if(valueAtIndex == value){
				values.remove(index);
				valueKeys.remove(index);
				count(-1);
				return true;
			}
			return false;
		}
		int subIndex = index - localValuesCount;
		for(int i = 0; i < subLists.size(); i++) {
			FastStringSortedList<T> sub = subLists.get(i);
			if(subIndex >= sub.size()) {
				subIndex -= sub.size();
				continue;
			}
			return sub.removeOnMatch(subIndex, value);
		}
		throw new IllegalStateException();
	}

	public boolean remove(String key, T value){
		boolean removedSomething = false;
		int foundIndex = getIndex(key);
		int lowestIndex = foundIndex;
		for (int i = foundIndex - 1; i >= 0; i--) {
			if(key.equals(getKey(i))) {
				lowestIndex = i;
				continue;
			}
			break;
		}
		int highestIndex = foundIndex;
		for (int i = foundIndex + 1; i < size(); i++) {
			if(key.equals(getKey(i))) {
				highestIndex = i;
				continue;
			}
			break;
		}
		for (int i = lowestIndex; i <= highestIndex; i++) {
			if(removeOnMatch(i, value)) {
				removedSomething = true;
				highestIndex--;
				i--;
			}
		}
		return removedSomething;
	}

	public int size() {
		return size;
	}

	private void count(int change){
		size += change;
		modificationCount++;
		if(parent != null)
			parent.count(change);
	}

	public boolean isRoot(){
		return depth == 0;
	}

	public boolean isDeepest(){
		return depth == maxDepth;
	}

	public char getKeyChar() {
		return keyChar;
	}

	public int getDepth() {
		return depth;
	}

	public int getMaxDepth() {
		return maxDepth;
	}

	@Nonnull
	@Override
	public Iterator<T> iterator() {
		return new Iter();
	}

	public String toString(int indent){
		StringBuilder stringBuilder = new StringBuilder();
		stringBuilder.append("{");
		if(depth > 0) {
			stringBuilder.append("\n");
			for (int i = 0; i <= indent; i++)
				stringBuilder.append("  ");
			stringBuilder.append("key char: " + keyChar);
		}
		stringBuilder.append("\n");
		for (int i = 0; i <= indent; i++)
			stringBuilder.append("  ");
		stringBuilder.append("local: " + (values == null ? "null" : Arrays.toString(values.toArray())));
		if(subLists != null) {
			stringBuilder.append(",\n");
			for (int i = 0; i <= indent; i++)
				stringBuilder.append("  ");
			stringBuilder.append("sub: [");
			stringBuilder.append("\n");
			for (int j = 0; j < subLists.size(); j++) {
				if(j > 0)
					stringBuilder.append(",\n");
				for (int i = 0; i <= indent + 1; i++)
					stringBuilder.append("  ");
				stringBuilder.append(subLists.get(j).toString(indent + 2));
			}
			stringBuilder.append("\n");
			for (int i = 0; i <= indent; i++)
				stringBuilder.append("  ");
			stringBuilder.append("]");
		}
		stringBuilder.append("\n");
		for (int i = 0; i < indent; i++) {
			stringBuilder.append("  ");
		}
		stringBuilder.append("}");
		return stringBuilder.toString();
	}

	public String toString(){
		return toString(0);
	}

	public void clear() {
		int countBeforeClear = size();
		if(subListKeyChars != null)
			subListKeyChars.clear();
		if(subLists != null)
			subLists.clear();
		if(valueKeys != null)
			valueKeys.clear();
		if(values != null)
			values.clear();
		count(-countBeforeClear);
	}

	private class Iter implements Iterator<T> {

		private final long initialModificationCount;
		private int currentIndex;
		private int nextSubIterIndex;
		private Iter subIter;

		private Iter() {
			this.initialModificationCount = modificationCount;
		}

		private void findCurrentSubIterator(){
			if(subLists == null)
				return;
			while(subIter == null || !subIter.hasNext()) {
				if(nextSubIterIndex >= subLists.size()) {
					subIter = null;
					return;
				}
				subIter = (Iter) subLists.get(nextSubIterIndex).iterator();
				nextSubIterIndex++;
			}
		}

		@Override
		public boolean hasNext() {
			if(values != null && currentIndex < values.size())
				return true;
			findCurrentSubIterator();
			return subIter != null;
		}

		@Override
		public T next() {
			if(initialModificationCount != modificationCount)
				throw new ConcurrentModificationException();
			if(values != null && currentIndex < values.size()){
				T result = values.get(currentIndex);
				currentIndex++;
				return result;
			}
			findCurrentSubIterator();
			if(subIter == null)
				throw new NoSuchElementException();
			return subIter.next();
		}

	}

}
