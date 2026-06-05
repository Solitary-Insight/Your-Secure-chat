package com.example.prod

import com.google.firebase.database.*

class FirebaseHelper<T>(
    private val reference: DatabaseReference,
    private val clazz: Class<T>
) {

    // ---------------------- CRUD ----------------------

    fun create(data: T, onComplete: (Boolean, String?) -> Unit) {
        val key = reference.push().key
        if (key == null) {
            onComplete(false, "Failed to generate key")
            return
        }
        reference.child(key).setValue(data)
            .addOnCompleteListener { task ->
                onComplete(task.isSuccessful, key)
            }
    }

    fun readOnce(onData: (List<T>) -> Unit, onError: (String) -> Unit) {
        reference.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<T>()
                for (child in snapshot.children) {
                    child.getValue(clazz)?.let { list.add(it) }
                }
                onData(list)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        })
    }

    // ✅ Variant that also returns keys
    fun readOnceWithKeys(onData: (List<Pair<T, String>>) -> Unit, onError: (String) -> Unit) {
        reference.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<Pair<T, String>>()
                for (child in snapshot.children) {
                    child.getValue(clazz)?.let { model ->
                        child.key?.let { list.add(model to it) }
                    }
                }
                onData(list)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        })
    }

    fun update(key: String, data: T, onComplete: (Boolean) -> Unit) {
        reference.child(key).setValue(data)
            .addOnCompleteListener { task ->
                onComplete(task.isSuccessful)
            }
    }

    fun updateFields(key: String, updates: Map<String, Any?>, onComplete: (Boolean) -> Unit) {
        reference.child(key).updateChildren(updates)
            .addOnCompleteListener { task ->
                onComplete(task.isSuccessful)
            }
    }

    fun delete(key: String, onComplete: (Boolean) -> Unit) {
        reference.child(key).removeValue()
            .addOnCompleteListener { task ->
                onComplete(task.isSuccessful)
            }
    }

    // ---------------------- LISTENERS ----------------------

    fun listenValue(
        onData: (List<T>) -> Unit,
        onError: (String) -> Unit
    ): ValueEventListener {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<T>()
                for (child in snapshot.children) {
                    child.getValue(clazz)?.let { list.add(it) }
                }
                onData(list)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        reference.addValueEventListener(listener)
        return listener
    }

    // ✅ Variant that also returns keys
    fun listenValueWithKeys(
        onData: (List<Pair<T, String>>) -> Unit,
        onError: (String) -> Unit
    ): ValueEventListener {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = mutableListOf<Pair<T, String>>()
                for (child in snapshot.children) {
                    child.getValue(clazz)?.let { model ->
                        child.key?.let { list.add(model to it) }
                    }
                }
                onData(list)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        reference.addValueEventListener(listener)
        return listener
    }

    fun listenChildren(
        onAdded: (T, String) -> Unit,
        onChanged: (T, String) -> Unit,
        onRemoved: (String) -> Unit,
        onMoved: (T, String) -> Unit,
        onError: (String) -> Unit
    ): ChildEventListener {
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                snapshot.getValue(clazz)?.let { onAdded(it, snapshot.key!!) }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                snapshot.getValue(clazz)?.let { onChanged(it, snapshot.key!!) }
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                snapshot.key?.let { onRemoved(it) }
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {
                snapshot.getValue(clazz)?.let { onMoved(it, snapshot.key!!) }
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        reference.addChildEventListener(listener)
        return listener
    }

    fun removeListener(listener: ValueEventListener) {
        reference.removeEventListener(listener)
    }

    fun removeListener(listener: ChildEventListener) {
        reference.removeEventListener(listener)
    }
}
